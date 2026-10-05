package com.cortcg.art;

/**
 * The two kinds of card art a player can capture: the art window of a normal card, or a foil's full-card art.
 * Shapes and the foil's text bands match how {@code SharedCardRenderer} draws them.
 */
public enum ArtMode
{
	/** the art window between the name and rarity bars; the whole image shows */
	MAIN("Main art (16:9)", "main", 16, 9, 1280, 720),
	/** a foil's whole card face; the name, flavor text and score are drawn over it */
	FOIL("Foil art (2:3)", "foil", 2, 3, 1000, 1500);

	/** Foil bands that text covers, as fractions of the art's height from the top. */
	public static final double FOIL_TITLE_END = 0.11;
	public static final double FOIL_FLAVOR_START = 0.63;
	public static final double FOIL_FLAVOR_END = 0.87;
	public static final double FOIL_SCORE_START = 0.91;
	/** Where faces and the subject should go on foil art. */
	public static final double FOIL_SAFE_TOP = 0.15;
	public static final double FOIL_SAFE_BOTTOM = 0.60;

	public final String label;
	/** in saved file names, e.g. zenyte-legend-foil.png */
	public final String fileSuffix;
	public final int ratioW;
	public final int ratioH;
	/** largest size art is saved at; smaller captures are kept at their own size rather than blown up */
	public final int maxWidth;
	public final int maxHeight;

	ArtMode(String label, String fileSuffix, int ratioW, int ratioH, int maxWidth, int maxHeight)
	{
		this.label = label;
		this.fileSuffix = fileSuffix;
		this.ratioW = ratioW;
		this.ratioH = ratioH;
		this.maxWidth = maxWidth;
		this.maxHeight = maxHeight;
	}

	public double aspect()
	{
		return ratioW / (double) ratioH;
	}
}
