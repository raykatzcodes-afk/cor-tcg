package com.cortcg.backend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.After;
import org.junit.Test;

/** Runs the real client against canned answers; nothing leaves the machine. */
public class CorApiClientTest
{
	private static final CorReporter REPORTER = new CorReporter("-1234567890123", "Lavasockz", "C o R");
	private static final String STATE_JSON = "{ \"rsn\": \"Lavasockz\", \"points\": 1240, \"totalEarned\": 5240,"
		+ " \"openedPacks\": 4, \"revision\": 9, \"pointsPerGz\": 10, \"cards\": [{ \"instanceId\": \"6f1c\","
		+ " \"cardId\": 12, \"name\": \"Ruby Raider\", \"foil\": false, \"condition\": 0.83,"
		+ " \"pulledBy\": \"Lavasockz\", \"pulledAt\": 1790000000000 }] }";
	private static final String CATALOG_JSON = "{ \"version\": \"3f9a1c2e\", \"packSize\": 5, \"foilChance\": 0.05,"
		+ " \"tierWeights\": { \"Common\": 50, \"Godly\": 0.3 },"
		+ " \"cards\": [{ \"id\": 12, \"name\": \"Ruby Raider\", \"category\": [\"CoR\", \"Gem League\"],"
		+ " \"tierLabel\": \"Uncommon\", \"score\": 30, \"foilScore\": 60, \"imageUrl\": \"/tcg/art/5c1d9e0f2a3b4c6d\","
		+ " \"foilImagePath\": null, \"artistName\": \"CoR art team\", \"examine\": \"Placeholder card.\" }],"
		+ " \"packs\": [{ \"id\": \"cor-starter\", \"name\": \"CoR Starter Pack\", \"category\": [\"CoR\"],"
		+ " \"collectionName\": null, \"price\": 1000, \"thumbnail\": null, \"image\": null }] }";
	private static final String PACK_JSON = "{ \"pointsBefore\": 1240, \"pointsAfter\": 240, \"price\": 1000,"
		+ " \"openedPacks\": 5, \"revision\": 10, \"pack\": { \"id\": \"cor-starter\", \"name\": \"CoR Starter Pack\" },"
		+ " \"pulls\": [{ \"instanceId\": \"6f1c\", \"cardId\": 12, \"name\": \"Ruby Raider\", \"displayName\": null,"
		+ " \"foil\": true, \"tierLabel\": \"Uncommon\", \"score\": 60, \"imageUrl\": \"/tcg/art/5c1d9e0f2a3b4c6d\","
		+ " \"condition\": 0.83, \"pulledBy\": \"Lavasockz\", \"pulledAt\": 1790000000000 }] }";

	/** What the fake server does with the nth request. */
	private interface Answer
	{
		Response to(Request request) throws IOException;
	}

	private final Gson gson = new Gson();
	private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
	private final List<Request> requests = Collections.synchronizedList(new ArrayList<>());
	private final List<String> bodies = Collections.synchronizedList(new ArrayList<>());

	@After
	public void tearDown()
	{
		scheduler.shutdownNow();
	}

	/** A client whose requests are answered in order by {@code answers}; the last one repeats. */
	private CorApiClient client(Answer... answers)
	{
		Interceptor fake = chain ->
		{
			Request request = chain.request();
			int index;
			synchronized (requests)
			{
				index = requests.size();
				requests.add(request);
			}
			if (request.body() != null)
			{
				Buffer buffer = new Buffer();
				request.body().writeTo(buffer);
				bodies.add(buffer.readUtf8());
			}
			return answers[Math.min(index, answers.length - 1)].to(request);
		};
		return new CorApiClient(new OkHttpClient.Builder().addInterceptor(fake).build(), gson, scheduler, 0L);
	}

	private static Answer answer(int status, String body)
	{
		return request -> new Response.Builder()
			.request(request)
			.protocol(Protocol.HTTP_1_1)
			.code(status)
			.message("test")
			.header("ETag", "\"3f9a1c2e\"")
			.body(ResponseBody.create(MediaType.parse("application/json"), body))
			.build();
	}

	private static Answer noAnswer()
	{
		return request ->
		{
			throw new IOException("timeout");
		};
	}

	private static <T> T get(CompletableFuture<T> future) throws Exception
	{
		return future.get(10, TimeUnit.SECONDS);
	}

	private static Throwable failureOf(CompletableFuture<?> future) throws Exception
	{
		try
		{
			get(future);
		}
		catch (ExecutionException ex)
		{
			return ex.getCause();
		}
		fail("expected the request to fail");
		return null;
	}

	@Test
	public void stateIsPostedWithTheReporterAndParsed() throws Exception
	{
		TcgStateResponse state = get(client(answer(200, STATE_JSON)).fetchState(REPORTER));

		assertEquals("POST", requests.get(0).method());
		assertEquals(CorEndpoints.API_BASE_URL + "/tcg/state", requests.get(0).url().toString());
		JsonObject reporter = gson.fromJson(bodies.get(0), JsonObject.class).getAsJsonObject("reporter");
		assertEquals("-1234567890123", reporter.get("accountHash").getAsString());
		assertEquals("Lavasockz", reporter.get("rsn").getAsString());
		assertEquals("C o R", reporter.get("clan").getAsString());

		assertEquals(1240, state.getPoints());
		assertEquals(5240, state.getTotalEarned());
		assertEquals(4, state.getOpenedPacks());
		assertEquals(9, state.getRevision());
		assertEquals(1, state.getCards().size());
		assertEquals("Ruby Raider", state.getCards().get(0).getName());
		assertEquals("6f1c", state.getCards().get(0).getInstanceId());
		assertEquals(1790000000000L, state.getCards().get(0).getPulledAt());
		assertEquals(0.83, state.getCards().get(0).getCondition(), 0.0001);
	}

	@Test
	public void anErrorStatusCarriesTheServersCode() throws Exception
	{
		CorApiException banned = (CorApiException) failureOf(
			client(answer(403, "{ \"error\": \"banned\" }")).fetchState(REPORTER));
		assertEquals(403, banned.getStatus());
		assertTrue(banned.is(CorApiException.BANNED));
		assertFalse(CorApiException.isRetryable(banned));
	}

	@Test
	public void anErrorThatIsNotJsonStillFailsWithItsStatus() throws Exception
	{
		CorApiException error = (CorApiException) failureOf(
			client(answer(502, "<html>Bad Gateway</html>")).fetchState(REPORTER));
		assertEquals(502, error.getStatus());
		assertEquals("", error.getCode());
		assertTrue(CorApiException.isRetryable(error));
	}

	@Test
	public void aBodyThatIsNotTheContractIsABadResponse() throws Exception
	{
		CorApiException error = (CorApiException) failureOf(client(answer(200, "[]")).fetchState(REPORTER));
		assertTrue(error.is(CorApiException.BAD_RESPONSE));
		assertFalse(CorApiException.isRetryable(error));
	}

	@Test
	public void catalogIsParsedAndItsEtagKept() throws Exception
	{
		CorApiClient.CatalogFetch fetch = get(client(answer(200, CATALOG_JSON)).fetchCatalog(null));

		assertEquals("GET", requests.get(0).method());
		assertEquals(CorEndpoints.API_BASE_URL + "/tcg/catalog", requests.get(0).url().toString());
		assertNull(requests.get(0).header("If-None-Match"));
		assertFalse(fetch.isNotModified());
		assertEquals("\"3f9a1c2e\"", fetch.getEtag());
		TcgCatalogResponse catalog = fetch.getCatalog();
		assertEquals("3f9a1c2e", catalog.getVersion());
		assertEquals(5, catalog.getPackSize());
		assertEquals(0.05, catalog.getFoilChance(), 0.0001);
		assertEquals(0.3, catalog.getTierWeights().get("Godly"), 0.0001);
		assertEquals("Ruby Raider", catalog.getCards().get(0).getName());
		assertEquals("/tcg/art/5c1d9e0f2a3b4c6d", catalog.getCards().get(0).getImageUrl());
		assertEquals(60, catalog.getCards().get(0).displayScore(true));
		assertEquals("cor-starter", catalog.getPacks().get(0).getId());
		assertEquals(1000, catalog.getPacks().get(0).getPrice());
	}

	@Test
	public void catalogSendsItsEtagAndTakes304AsUnchanged() throws Exception
	{
		CorApiClient.CatalogFetch fetch = get(client(answer(304, "")).fetchCatalog("\"3f9a1c2e\""));

		assertEquals("\"3f9a1c2e\"", requests.get(0).header("If-None-Match"));
		assertTrue(fetch.isNotModified());
		assertNull(fetch.getCatalog());
		assertEquals("\"3f9a1c2e\"", fetch.getEtag());
	}

	@Test
	public void packOpenIsRetriedWithTheSameRequestId() throws Exception
	{
		CorApiClient client = client(noAnswer(), answer(503, "{ \"error\": \"unavailable\" }"), answer(200, PACK_JSON));

		PackOpenResponse opened = get(client.openPack(REPORTER, "cor-starter", "0b8f6c1e-5d1a-4f0e-9a52-7c1d2e3f4a5b"));

		assertEquals(3, requests.size());
		for (String body : bodies)
		{
			JsonObject sent = gson.fromJson(body, JsonObject.class);
			assertEquals("0b8f6c1e-5d1a-4f0e-9a52-7c1d2e3f4a5b", sent.get("requestId").getAsString());
			assertEquals("cor-starter", sent.get("packId").getAsString());
			assertEquals("Lavasockz", sent.getAsJsonObject("reporter").get("rsn").getAsString());
		}
		assertEquals(CorEndpoints.API_BASE_URL + "/tcg/packs/open", requests.get(0).url().toString());
		assertEquals(240, opened.getPointsAfter());
		assertEquals(10, opened.getRevision());
		assertEquals("Ruby Raider", opened.getPulls().get(0).getName());
		assertTrue(opened.getPulls().get(0).isFoil());
	}

	@Test
	public void packOpenGivesUpAfterThreeTries() throws Exception
	{
		Throwable failure = failureOf(client(noAnswer()).openPack(REPORTER, "cor-starter", "id-1"));

		assertEquals(CorApiClient.PACK_OPEN_ATTEMPTS, requests.size());
		assertFalse(failure instanceof CorApiException);
		assertTrue(CorApiException.isRetryable(failure));
	}

	@Test
	public void aRefusedPackOpenIsNotSentAgain() throws Exception
	{
		CorApiException refused = (CorApiException) failureOf(
			client(answer(402, "{ \"error\": \"not_enough_points\", \"points\": 240, \"price\": 1000 }"))
				.openPack(REPORTER, "cor-starter", "id-1"));

		assertEquals(1, requests.size());
		assertTrue(refused.is(CorApiException.NOT_ENOUGH_POINTS));
		assertEquals(Long.valueOf(240), refused.getPoints());
		assertEquals(Long.valueOf(1000), refused.getPrice());
	}

	@Test
	public void aStoppedClientDoesNotRetry() throws Exception
	{
		CorApiClient client = client(noAnswer());
		client.stop();

		failureOf(client.openPack(REPORTER, "cor-starter", "id-1"));

		assertEquals(1, requests.size());
	}
}
