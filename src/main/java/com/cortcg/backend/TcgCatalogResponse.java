package com.cortcg.backend;

import com.cortcg.catalog.BoosterPackDefinition;
import com.cortcg.catalog.CardDefinition;
import java.util.List;
import java.util.Map;
import lombok.Data;

/** {@code GET /v1/tcg/catalog}: the same shape as the bundled {@code cards.json} and {@code packs.json}. */
@Data
public class TcgCatalogResponse
{
	/** changes whenever a card, pack or setting changes; also sent as the {@code ETag} */
	private String version;
	private int packSize;
	/** chance of each card being foil; the server rolls, this is only for showing odds */
	private Double foilChance;
	/** rarity label to weight; the server rolls, this is only for showing odds */
	private Map<String, Double> tierWeights;
	private List<CardDefinition> cards;
	private List<BoosterPackDefinition> packs;
}
