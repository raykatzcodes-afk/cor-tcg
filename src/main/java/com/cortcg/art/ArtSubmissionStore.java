package com.cortcg.art;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.LinkBrowser;

/**
 * Saves card art submissions to {@code .runelite/plugin-data/cor-tcg/submissions}, for players to share in the
 * CoR Discord. Per card: {@code <name>-main.png} or {@code <name>-foil.png} (the art), {@code <name>-card.png} (how
 * the card would look) and {@code <name>.txt} (the details). Nothing is uploaded anywhere.
 */
@Slf4j
@Singleton
public class ArtSubmissionStore
{
	static final String FOLDER = "submissions";

	private volatile Filepath directory;

	/** Set by the plugin on start, from its RuneLite plugin data folder. */
	public void setPluginDirectory(Filepath pluginDirectory)
	{
		directory = pluginDirectory == null ? null : pluginDirectory.joinSegment(FOLDER);
	}

	/**
	 * Writes the art, the card preview and the details. Disk I/O: call off the client thread.
	 * @return the name the files were saved under
	 */
	public String save(ArtSubmission submission, BufferedImage art, BufferedImage cardPreview) throws IOException
	{
		Filepath dir = requireDirectory();
		dir.createDirectories();
		String slug = submission.slug();
		writePng(dir.joinSegment(slug + "-" + submission.getMode().fileSuffix + ".png"), art);
		if (cardPreview != null)
		{
			writePng(dir.joinSegment(slug + "-card.png"), cardPreview);
		}
		dir.joinSegment(slug + ".txt").write(submission.detailsText().getBytes(StandardCharsets.UTF_8));
		return slug;
	}

	/** Opens the submissions folder in the computer's file browser. */
	public void openFolder()
	{
		try
		{
			Filepath dir = requireDirectory();
			dir.createDirectories();
			LinkBrowser.open(dir.toString());
		}
		catch (IOException ex)
		{
			log.warn("CoR TCG: could not open the submissions folder", ex);
		}
	}

	private Filepath requireDirectory() throws IOException
	{
		Filepath dir = directory;
		if (dir == null)
		{
			throw new IOException("submissions folder not set");
		}
		return dir;
	}

	private static void writePng(Filepath file, BufferedImage image) throws IOException
	{
		try (OutputStream out = file.openOutputStream())
		{
			if (!ImageIO.write(image, "png", out))
			{
				throw new IOException("no PNG writer");
			}
		}
	}
}
