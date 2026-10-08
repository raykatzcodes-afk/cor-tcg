package com.cortcg.backend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.cortcg.CorTcgConfig;
import java.io.IOException;
import org.junit.Test;

public class CorStatusTest
{
	@Test
	public void theSettingComesFirstThenLoginThenTheWorld()
	{
		assertEquals(CorStatus.SYNC_OFF, CorStatus.resolve(false, false, true, CorStatus.CONNECTED));
		assertEquals(CorStatus.LOGGED_OUT, CorStatus.resolve(true, false, true, CorStatus.CONNECTED));
		assertEquals(CorStatus.RESTRICTED_WORLD, CorStatus.resolve(true, true, true, CorStatus.CONNECTED));
		assertEquals(CorStatus.CONNECTED, CorStatus.resolve(true, true, false, CorStatus.CONNECTED));
		assertEquals(CorStatus.NO_CLAN, CorStatus.resolve(true, true, false, CorStatus.NO_CLAN));
		assertEquals(CorStatus.WAITING, CorStatus.resolve(true, true, false, null));
	}

	@Test
	public void theSettingOffMessageNamesTheSettingToTurnOn()
	{
		assertTrue(CorStatus.SYNC_OFF.getMessage().contains("can't earn or spend points"));
		assertTrue(CorStatus.SYNC_OFF.getMessage().contains(CorTcgConfig.SERVER_SYNC_NAME));
		assertEquals(CorConnectionState.DISCONNECTED, CorStatus.SYNC_OFF.getConnectionState());
	}

	@Test
	public void failuresMapToTheirStatus()
	{
		assertEquals(CorStatus.BANNED, CorStatus.forFailure(new CorApiException(403, "banned", null, null)));
		assertEquals(CorStatus.WRONG_CLAN, CorStatus.forFailure(new CorApiException(403, "wrong_clan", null, null)));
		assertEquals(CorStatus.NAME_TAKEN, CorStatus.forFailure(new CorApiException(409, "name_taken", null, null)));
		assertEquals(CorStatus.RATE_LIMITED, CorStatus.forFailure(new CorApiException(429, "", null, null)));
		assertEquals(CorStatus.UNREACHABLE, CorStatus.forFailure(new CorApiException(500, "", null, null)));
		assertEquals(CorStatus.UNREACHABLE, CorStatus.forFailure(new IOException("timeout")));
		assertEquals(CorStatus.UNREACHABLE, CorStatus.forFailure(null));
	}

	@Test
	public void aBannedProfileShowsAsOnHold()
	{
		assertEquals(CorSession.ACCOUNT_QUARANTINED_STATUS, CorStatus.BANNED.getMessage());
		assertEquals(CorConnectionState.ERROR, CorStatus.BANNED.getConnectionState());
	}

	@Test
	public void reporterNeedsAnAccountANameAndAClan()
	{
		assertNull(CorReporter.of(-1L, "Lavasockz", "C o R"));
		assertNull(CorReporter.of(42L, null, "C o R"));
		assertNull(CorReporter.of(42L, "Lavasockz", null));
		assertNull(CorReporter.of(42L, "Lavasockz", "  "));

		CorReporter reporter = CorReporter.of(-1234567890123L, "Lava sockz", "C o R");
		assertEquals("-1234567890123", reporter.getAccountHash());
		assertEquals("Lava sockz", reporter.getRsn());
		assertEquals("C o R", reporter.getClan());
	}
}
