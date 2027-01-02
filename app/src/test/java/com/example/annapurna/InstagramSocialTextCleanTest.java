// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Instagram captions that mix hashtags and @mentions into ingredient lines (#552). */
public class InstagramSocialTextCleanTest {

    private static WebRecipeParserUtil.ParsedWebRecipe parseCaption(String caption) {
        String html = "<html><head>"
                + "<meta property=\"og:title\" content=\"Priya Kitchen on Instagram\">"
                + "<meta property=\"og:description\" content=\"5K likes, 12 comments - priyakitchen on June 1, 2026: &quot;"
                + caption + "&quot;\">"
                + "</head></html>";
        return WebRecipeParserUtil.parseInstagramHtml(html);
    }

    @Test
    public void removesHashtagsAndMentionsFromIngredientLines() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = parseCaption("Masala Oats by @priyakitchen\\n"
                + "Ingredients:\\n"
                + "- 1 cup oats @quakerindia\\n"
                + "- 2 tbsp ghee #homemade #desi\\n"
                + "- #healthy 1/2 tsp salt\\n"
                + "- 1 tomato (chopped) via @fresh.farm_co\\n"
                + "- @spicebox 1 tsp turmeric\\n"
                + "Instructions:\\n"
                + "Cook the oats in ghee.");

        assertEquals("Masala Oats", parsed.name);
        assertEquals("1 cup oats\n2 tbsp ghee\n1/2 tsp salt\n1 tomato (chopped)\n1 tsp turmeric",
                parsed.ingredients);
        assertEquals("1. Cook the oats in ghee.", parsed.instructions);
    }

    @Test
    public void keepsCaptionWithoutSocialTextUnchanged() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = parseCaption("Masala Oats\\n"
                + "Ingredients:\\n"
                + "- 1 cup oats\\n"
                + "- 2 tbsp ghee\\n"
                + "- 1/2 tsp salt\\n"
                + "Instructions:\\n"
                + "Cook the oats in ghee.");

        assertEquals("Masala Oats", parsed.name);
        assertEquals("1 cup oats\n2 tbsp ghee\n1/2 tsp salt", parsed.ingredients);
    }

    @Test
    public void keepsAtSignsThatAreNotMentions() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = parseCaption("Baked Cake\\n"
                + "Ingredients:\\n"
                + "- 2 cups flour @ 40 rupees\\n"
                + "- 1 cup milk @200ml per cup\\n"
                + "- Order at orders@cakeshop.in\\n"
                + "Instructions:\\n"
                + "Bake for 30 minutes.");

        assertEquals("2 cups flour @ 40 rupees\n1 cup milk @200ml per cup\nOrder at orders@cakeshop.in",
                parsed.ingredients);
    }
}
