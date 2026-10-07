package com.cortcg.backend;

import java.io.IOException;
import lombok.Getter;

/**
 * The CoR clan server answered, but not with what was asked for: an error status with its
 * {@code { "error": "<code>" }} body, or a body that could not be read. A request that never got an answer
 * fails with a plain {@link IOException} instead.
 */
@Getter
public class CorApiException extends IOException
{
	public static final String NOT_ENOUGH_POINTS = "not_enough_points";
	public static final String UNKNOWN_PACK = "unknown_pack";
	public static final String EMPTY_PACK = "empty_pack";
	public static final String BANNED = "banned";
	public static final String WRONG_CLAN = "wrong_clan";
	public static final String NAME_TAKEN = "name_taken";
	/** not a server code: the response body was not the JSON the contract describes */
	public static final String BAD_RESPONSE = "bad_response";

	private final int status;
	/** the server's error code, or {@code ""} if the body had none */
	private final String code;
	/** the balance sent with {@code not_enough_points}, or null */
	private final Long points;
	/** the pack price sent with {@code not_enough_points}, or null */
	private final Long price;

	public CorApiException(int status, String code, Long points, Long price)
	{
		super("CoR clan server: HTTP " + status + (code == null || code.isEmpty() ? "" : " " + code));
		this.status = status;
		this.code = code == null ? "" : code;
		this.points = points;
		this.price = price;
	}

	public boolean is(String errorCode)
	{
		return code.equals(errorCode);
	}

	/**
	 * Whether asking again could work: the request got no answer (network failure or timeout), or the server
	 * itself failed. A pack open is only safe to send again with the same request id.
	 */
	public static boolean isRetryable(Throwable failure)
	{
		if (failure instanceof CorApiException)
		{
			return ((CorApiException) failure).getStatus() >= 500;
		}
		return failure instanceof IOException;
	}
}
