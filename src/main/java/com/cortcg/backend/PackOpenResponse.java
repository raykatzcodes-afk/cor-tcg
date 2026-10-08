package com.cortcg.backend;

import java.util.List;
import lombok.Data;

/** {@code POST /v1/tcg/packs/open}: what the pack cost and the cards the server rolled. */
@Data
public class PackOpenResponse
{
	private long pointsBefore;
	private long pointsAfter;
	private int price;
	private long openedPacks;
	private long revision;
	private Pack pack;
	private List<Pull> pulls;

	@Data
	public static class Pack
	{
		private String id;
		private String name;
	}

	/** One rolled card. {@code score} is already the foil score when the card is foil. */
	@Data
	public static class Pull
	{
		private String instanceId;
		private Long cardId;
		private String name;
		private String displayName;
		private boolean foil;
		private String tierLabel;
		private long score;
		private String imageUrl;
		private String foilImagePath;
		private String artistName;
		private String artistColor;
		private String artistUrl;
		private String examine;
		private Double condition;
		private String pulledBy;
		private long pulledAt;
		private String wikiPage;
	}
}
