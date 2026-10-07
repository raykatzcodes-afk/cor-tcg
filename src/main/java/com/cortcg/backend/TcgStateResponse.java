package com.cortcg.backend;

import java.util.List;
import lombok.Data;

/** {@code POST /v1/tcg/state}: the reporter's points and cards. */
@Data
public class TcgStateResponse
{
	private String rsn;
	private long points;
	private long totalEarned;
	private long openedPacks;
	/** goes up whenever the points or cards change */
	private long revision;
	private long pointsPerGz;
	private List<Card> cards;

	/** One owned copy of a card. */
	@Data
	public static class Card
	{
		private String instanceId;
		private Long cardId;
		/** the card name the collection is keyed by */
		private String name;
		private boolean foil;
		private Double condition;
		private String pulledBy;
		private long pulledAt;
	}
}
