package com.cortcg.backend;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * The CoR clan server's TCG endpoints (see "API for the plugins" in the cor-clan-api README). Every call runs
 * on OkHttp's thread pool and completes its future there: with the response, or exceptionally with a
 * {@link CorApiException} (the server refused) or another {@link IOException} (no answer).
 */
@Slf4j
@Singleton
public class CorApiClient
{
	/** Times a pack open is sent in total before giving up; every attempt carries the same request id. */
	static final int PACK_OPEN_ATTEMPTS = 3;
	private static final long PACK_OPEN_RETRY_DELAY_MS = 1_000L;
	private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

	/** Result of a catalog fetch: the new catalog, or {@code notModified} when the server still has ours. */
	@Value
	public static class CatalogFetch
	{
		boolean notModified;
		/** the response's {@code ETag}, to send back as {@code If-None-Match}; null if it had none */
		String etag;
		TcgCatalogResponse catalog;
	}

	/** Body of {@code POST /v1/tcg/state}. */
	@Value
	static class StateRequest
	{
		CorReporter reporter;
	}

	/** Body of {@code POST /v1/tcg/packs/open}. */
	@Value
	static class PackOpenRequest
	{
		CorReporter reporter;
		String packId;
		String requestId;
	}

	/** The shape of an error body. {@code points} and {@code price} come with {@code not_enough_points}. */
	private static final class ErrorBody
	{
		String error;
		Long points;
		Long price;
	}

	private final OkHttpClient okHttpClient;
	private final Gson gson;
	private final ScheduledExecutorService scheduler;
	private final long packOpenRetryDelayMs;
	private volatile boolean stopped;
	private volatile ScheduledFuture<?> pendingRetry;

	@Inject
	CorApiClient(OkHttpClient okHttpClient, Gson gson, ScheduledExecutorService scheduler)
	{
		this(okHttpClient, gson, scheduler, PACK_OPEN_RETRY_DELAY_MS);
	}

	CorApiClient(OkHttpClient okHttpClient, Gson gson, ScheduledExecutorService scheduler, long packOpenRetryDelayMs)
	{
		this.okHttpClient = okHttpClient;
		this.gson = gson;
		this.scheduler = scheduler;
		this.packOpenRetryDelayMs = packOpenRetryDelayMs;
	}

	/** Allows pack-open retries again after {@link #stop()}. */
	public void start()
	{
		stopped = false;
	}

	/** Drops a pack-open retry that is still waiting; called when the plugin shuts down. */
	public void stop()
	{
		stopped = true;
		ScheduledFuture<?> retry = pendingRetry;
		pendingRetry = null;
		if (retry != null)
		{
			retry.cancel(false);
		}
	}

	/**
	 * {@code GET /v1/tcg/catalog}.
	 * @param etag the {@code ETag} of the catalog already held, sent as {@code If-None-Match}; null for none
	 */
	public CompletableFuture<CatalogFetch> fetchCatalog(String etag)
	{
		Request.Builder request = new Request.Builder().url(CorEndpoints.apiUrl("/tcg/catalog")).get();
		if (etag != null && !etag.isEmpty())
		{
			request.header("If-None-Match", etag);
		}
		CompletableFuture<CatalogFetch> future = new CompletableFuture<>();
		okHttpClient.newCall(request.build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException ex)
			{
				future.completeExceptionally(ex);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (response)
				{
					if (response.code() == 304)
					{
						future.complete(new CatalogFetch(true, etag, null));
						return;
					}
					TcgCatalogResponse catalog = read(response, TcgCatalogResponse.class);
					future.complete(new CatalogFetch(false, response.header("ETag"), catalog));
				}
				catch (IOException ex)
				{
					future.completeExceptionally(ex);
				}
			}
		});
		return future;
	}

	/** {@code POST /v1/tcg/state}: the reporter's points and cards. */
	public CompletableFuture<TcgStateResponse> fetchState(CorReporter reporter)
	{
		return post("/tcg/state", new StateRequest(reporter), TcgStateResponse.class);
	}

	/**
	 * {@code POST /v1/tcg/packs/open}. When a request gets no answer (network failure, timeout or a server
	 * error) it is sent again with the same {@code requestId}, up to {@value #PACK_OPEN_ATTEMPTS} times in
	 * total: the server returns the same pack for a request id it has already seen, so nothing is charged twice.
	 * @param requestId a fresh UUID for this purchase
	 */
	public CompletableFuture<PackOpenResponse> openPack(CorReporter reporter, String packId, String requestId)
	{
		CompletableFuture<PackOpenResponse> result = new CompletableFuture<>();
		attemptOpenPack(new PackOpenRequest(reporter, packId, requestId), 1, result);
		return result;
	}

	private void attemptOpenPack(PackOpenRequest request, int attempt, CompletableFuture<PackOpenResponse> result)
	{
		post("/tcg/packs/open", request, PackOpenResponse.class).whenComplete((response, failure) ->
		{
			if (failure == null)
			{
				result.complete(response);
				return;
			}
			if (stopped || attempt >= PACK_OPEN_ATTEMPTS || !CorApiException.isRetryable(failure))
			{
				result.completeExceptionally(failure);
				return;
			}
			log.debug("CoR TCG: pack open attempt {} got no answer, sending request {} again",
				attempt, request.getRequestId(), failure);
			try
			{
				pendingRetry = scheduler.schedule(() -> attemptOpenPack(request, attempt + 1, result),
					packOpenRetryDelayMs, TimeUnit.MILLISECONDS);
			}
			catch (RejectedExecutionException ex)
			{
				result.completeExceptionally(failure);
			}
		});
	}

	private <T> CompletableFuture<T> post(String path, Object body, Class<T> type)
	{
		Request request = new Request.Builder()
			.url(CorEndpoints.apiUrl(path))
			.post(RequestBody.create(JSON, gson.toJson(body)))
			.build();
		CompletableFuture<T> future = new CompletableFuture<>();
		okHttpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException ex)
			{
				future.completeExceptionally(ex);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (response)
				{
					future.complete(read(response, type));
				}
				catch (IOException ex)
				{
					future.completeExceptionally(ex);
				}
			}
		});
		return future;
	}

	/** The response body as {@code type}; a {@link CorApiException} for an error status or an unreadable body. */
	private <T> T read(Response response, Class<T> type) throws IOException
	{
		ResponseBody body = response.body();
		String text = body == null ? "" : body.string();
		if (!response.isSuccessful())
		{
			throw errorFrom(response.code(), text);
		}
		T parsed;
		try
		{
			parsed = gson.fromJson(text, type);
		}
		catch (JsonParseException ex)
		{
			throw new CorApiException(response.code(), CorApiException.BAD_RESPONSE, null, null);
		}
		if (parsed == null)
		{
			throw new CorApiException(response.code(), CorApiException.BAD_RESPONSE, null, null);
		}
		return parsed;
	}

	/** Reads {@code { "error": "<code>" }}; a body that is not that still gives an exception with the status. */
	private CorApiException errorFrom(int status, String text)
	{
		ErrorBody error = null;
		try
		{
			error = gson.fromJson(text, ErrorBody.class);
		}
		catch (JsonParseException ex)
		{
			log.debug("CoR TCG: HTTP {} with a body that is not JSON", status);
		}
		if (error == null)
		{
			return new CorApiException(status, "", null, null);
		}
		return new CorApiException(status, error.error, error.points, error.price);
	}
}
