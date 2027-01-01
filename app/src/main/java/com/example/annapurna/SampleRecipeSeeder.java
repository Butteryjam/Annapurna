// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.List;

/**
 * Provides 58 curated everyday Indian home starter recipes (vegetarian dals,
 * sabzis, rotis, rice, South Indian classics, egg, chicken, fish, prawn,
 * mutton, beverages, chutneys, raitas, and sweets) with offline bundled photos
 * and full modern nutrition metadata.
 */
public final class SampleRecipeSeeder {

    public static final String NUTRITION_SOURCE_IFCT = "ifct_curated";

    private SampleRecipeSeeder() {
    }

    /**
     * First launch opt in rule: offer starter recipes once, only while the
     * vault is still empty. A vault with recipes marks the offer seen
     * silently, so clearing recipes later never brings the prompt back.
     */
    public static boolean shouldOfferOnFirstLaunch(boolean promptAlreadySeen, int recipeCount) {
        return !promptAlreadySeen && recipeCount <= 0;
    }

    public static List<RecipeEntity> createStarterRecipes() {
        return createStarterRecipes(LanguageHelper.LANGUAGE_ENGLISH);
    }

    /** Starter recipes in Hindi when Hindi is the selected app language. */
    public static List<RecipeEntity> createStarterRecipes(boolean hindi) {
        return createStarterRecipes(
                hindi ? LanguageHelper.LANGUAGE_HINDI : LanguageHelper.LANGUAGE_ENGLISH);
    }

    /** Starter recipes localized to Hindi, Marathi, Gujarati, Tamil, Bengali, or English. */
    public static List<RecipeEntity> createStarterRecipes(String languageCode) {
        List<RecipeEntity> starters = new ArrayList<>(60);
        SampleRecipeCatalogVeg.addAll(starters);
        SampleRecipeCatalogNonVegAndMore.addAll(starters);

        String lang = languageCode != null ? languageCode.trim() : LanguageHelper.LANGUAGE_ENGLISH;
        if (LanguageHelper.LANGUAGE_HINDI.equals(lang)) {
            applyHindiOverlay(starters);
        } else if (LanguageHelper.LANGUAGE_MARATHI.equals(lang)) {
            applyMarathiOverlay(starters);
        } else if (LanguageHelper.LANGUAGE_GUJARATI.equals(lang)) {
            applyGujaratiOverlay(starters);
        } else if (LanguageHelper.LANGUAGE_TAMIL.equals(lang)) {
            applyTamilOverlay(starters);
        } else if (LanguageHelper.LANGUAGE_BENGALI.equals(lang)) {
            applyBengaliOverlay(starters);
        }
        return starters;
    }

    static RecipeEntity build(
            String name, String chef, String category, String difficulty,
            int prepMin, int cookMin, int servings, String occasion,
            String imageSlug, String cookware, String dietaryTags, String yieldText,
            String ingredients, String instructions,
            String secretTip, String cookingNotes,
            String calories, String protein, String carbs, String fats,
            String fiber, String sugar, String sodium, String saturatedFat,
            String servingWeightGrams) {
        RecipeEntity r = new RecipeEntity(name, chef, category, "");
        r.setDifficulty(difficulty);
        r.setPrepTimeMinutes(prepMin);
        r.setCookTimeMinutes(cookMin);
        r.setServings(servings);
        r.setOccasion(occasion);
        r.setThumbnailUrl(SampleRecipeImages.uriFor(imageSlug));
        r.setCookware(cookware);
        r.setDietaryTags(dietaryTags);
        r.setYieldText(yieldText);
        r.setIngredients(ingredients);
        r.setInstructions(instructions);
        r.setSecretTip(secretTip);
        r.setCookingNotes(cookingNotes);
        r.setCalories(calories);
        r.setProtein(protein);
        r.setCarbs(carbs);
        r.setFats(fats);
        r.setFiber(fiber);
        r.setSugar(sugar);
        r.setSodium(sodium);
        r.setSaturatedFat(saturatedFat);
        r.setServingWeightGrams(servingWeightGrams);
        r.setNutritionSource(NUTRITION_SOURCE_IFCT);
        r.setSourceLanguage(LanguageHelper.LANGUAGE_ENGLISH);
        return r;
    }

    private static void applyHindiOverlay(List<RecipeEntity> starters) {
        String[] localizedNames = new String[] {
                "दादी की दाल तड़का", "ढाबा स्टाइल दाल फ्राई", "क्रीमी दाल मखनी", "पंजाबी राजमा मसाला",
                "अमृतसरी छोले", "पंजाबी कढ़ी पकौड़ा", "मूंग दाल खिचड़ी", "होम स्टाइल पालक पनीर",
                "झटपट पनीर भुर्जी", "मटर पनीर", "आलू गोभी सूखी सब्जी", "पंजाबी जीरा आलू",
                "भिंडी मसाला", "धुआंधार बैंगन भरता", "लौकी चना दाल सब्जी", "मिक्स वेज सब्जी",
                "गेहूं का फुल्का (रोटी)", "आलू पराठा", "पालक पनीर पराठा", "सादा तवा पराठा",
                "स्टीम्ड बासमती चावल", "सुगंधित जीरा राइस", "वेजिटेबल पुलाव", "साउथ इंडियन लेमन राइस",
                "ठंडा दही चावल", "सॉफ्ट इडली और सांभर", "क्रिस्पी मसाला डोसा", "रवा उपमा",
                "क्लासिक मसाला ऑमलेट", "पालक चीज ऑमलेट", "घर जैसा अंडा करी", "स्ट्रीट स्टाइल एग भुर्जी",
                "एग फ्राइड राइस", "होम स्टाइल चिकन करी", "क्लासिक बटर चिकन", "चिकन दम बिरयानी",
                "पेपर चिकन ड्राई फ्राई", "पालक चिकन", "चिकन कीमा मटर", "होम स्टाइल रोहू मछली करी",
                "गोवन नारियल मछली करी", "क्रिस्पी तवा फिश फ्राई", "मसाला झींगा करी", "घर जैसा मटन करी",
                "कड़क मसाला चाय", "अदरक इलायची चाय", "साउथ इंडियन फिल्टर कॉफी", "क्लासिक कोल्ड कॉफी",
                "मीठी पंजाबी लस्सी", "मसाला छाछ", "शिकंजी (नींबू पानी)", "हल्दी दूध",
                "पुदीना धनिया चटनी", "नारियल चटनी", "खीरा रायता", "बूंदी रायता",
                "रोस्टेड मसाला पापड़", "त्योहारी बेसन लड्डू"
        };
        applyNameOverlay(starters, localizedNames, "दादी", "नानी", "मम्मी");
        SampleRecipeHindiContent.apply(starters);
    }

    /**
     * Stable identity of a starter recipe across app languages: its English
     * catalog name, carried in originalName by localized overlays and used
     * as the display name itself in English. Returns an empty string for a
     * null recipe.
     */
    public static String sampleKeyFor(RecipeEntity recipe) {
        if (recipe == null) return "";
        String key = recipe.getOriginalName();
        if (key == null || key.trim().isEmpty()) key = recipe.getName();
        return key == null ? "" : key.trim().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Starters that are not already present in {@code existing}, matching on
     * the stable sample key as well as the display name. Seeding in English
     * and later in Hindi (or the reverse) therefore adds nothing twice,
     * unlike a name and chef only comparison where both fields change with
     * the language. Callers that load samples should pass the stored
     * recipes (with originalName) and insert only the returned list.
     */
    public static List<RecipeEntity> filterNewStarters(
            List<RecipeEntity> existing, List<RecipeEntity> starters) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (existing != null) {
            for (RecipeEntity recipe : existing) {
                if (recipe == null) continue;
                String key = sampleKeyFor(recipe);
                if (!key.isEmpty()) seen.add(key);
                if (recipe.getName() != null) {
                    seen.add(recipe.getName().trim().toLowerCase(java.util.Locale.ROOT));
                }
            }
        }
        List<RecipeEntity> fresh = new ArrayList<>();
        if (starters != null) {
            for (RecipeEntity starter : starters) {
                if (starter == null) continue;
                String key = sampleKeyFor(starter);
                String name = starter.getName() == null ? ""
                        : starter.getName().trim().toLowerCase(java.util.Locale.ROOT);
                if (seen.contains(key) || (!name.isEmpty() && seen.contains(name))) {
                    continue;
                }
                seen.add(key);
                if (!name.isEmpty()) seen.add(name);
                fresh.add(starter);
            }
        }
        return fresh;
    }

    /**
     * Existing starter rows that still hold the untouched English catalog
     * content, returned as localized copies preserving id and favourite
     * state. Rows the user edited are left alone, because their ingredients
     * or instructions no longer match the English catalog. This lets a user
     * who loaded samples in English and later switches app language get
     * localized samples instead of English bodies with no way to refresh.
     */
    public static List<RecipeEntity> relocalizeExistingStarters(
            List<RecipeEntity> existing, List<RecipeEntity> localizedStarters) {
        List<RecipeEntity> updated = new ArrayList<>();
        if (existing == null || localizedStarters == null) return updated;
        java.util.Map<String, RecipeEntity> englishByKey = new java.util.HashMap<>();
        for (RecipeEntity english : createStarterRecipes(LanguageHelper.LANGUAGE_ENGLISH)) {
            englishByKey.put(sampleKeyFor(english), english);
        }
        java.util.Map<String, RecipeEntity> localizedByKey = new java.util.HashMap<>();
        for (RecipeEntity starter : localizedStarters) {
            localizedByKey.put(sampleKeyFor(starter), starter);
        }
        for (RecipeEntity row : existing) {
            if (row == null) continue;
            String key = sampleKeyFor(row);
            RecipeEntity english = englishByKey.get(key);
            RecipeEntity localized = localizedByKey.get(key);
            if (english == null || localized == null) continue;
            if (java.util.Objects.equals(row.getName(), localized.getName())
                    && java.util.Objects.equals(row.getIngredients(), localized.getIngredients())) {
                continue;
            }
            boolean untouchedEnglish = java.util.Objects.equals(
                    row.getIngredients(), english.getIngredients())
                    && java.util.Objects.equals(row.getInstructions(), english.getInstructions());
            if (!untouchedEnglish) continue;
            localized.setId(row.getId());
            localized.setFavorite(row.isFavorite());
            updated.add(localized);
        }
        return updated;
    }

    private static void applyMarathiOverlay(List<RecipeEntity> starters) {
        String[] localizedNames = new String[] {
                "आजीची डाळ तडका", "ढाबा स्टाइल डाळ फ्राय", "क्रीमी डाळ मखनी", "पंजाबी राजमा मसाला",
                "अमृतसरी छोले", "पंजाबी कढी पकोडा", "मूग डाळ खिचडी", "घरगुती पालक पनीर",
                "झटपट पनीर भुर्जी", "मटार पनीर", "बटाटा फ्लॉवर सुकी भाजी", "पंजाबी जिरे बटाटा",
                "भेंडी मसाला", "वांग्याचे भरीत", "दुधी चणा डाळ भाजी", "मिक्स व्हेज भाजी",
                "गव्हाची फुलका पोळी", "आलू पराठा", "पालक पनीर पराठा", "साधा तवा पराठा",
                "वाफवलेला बासमती भात", "सुगंधी जिरा राइस", "व्हेज पुलाव", "लेमन राइस",
                "थंड दही भात", "मऊ इडली आणि सांबार", "कुरकुरीत मसाला डोसा", "रवा उपमा",
                "क्लासिक मसाला ऑम्लेट", "पालक चीज ऑम्लेट", "घरगुती अंडा करी", "स्ट्रीट स्टाइल एग भुर्जी",
                "एग फ्राइड राইস", "घरगुती चिकन करी", "क्लासिक बटर चिकन", "चिकन दम बिर्याणी",
                "पेपर चिकन ड्राय फ्राय", "पालक चिकन", "चिकन कीमा मटार", "घरगुती रोहू माशाचे कालवण",
                "गोवन नारळ फिश करी", "कुरकुरीत तवा फिश फ्राय", "मसाला कोळंबी करी", "घरगुती मटण रस्सा",
                "कडक मसाला चहा", "आले वेलची चहा", "साउथ इंडियन फिल्टर कॉफी", "क्लासिक कोल्ड कॉफी",
                "गोड पंजाबी लस्सी", "मसाला ताक", "शिकंजी (लिंबू सरबत)", "हळद दूध",
                "पुदिना कोथिंबीर चटणी", "नारळाची चटणी", "काकडी कोशिंबीर रायता", "बुंदी रायता",
                "भाजलेला मसाला पापड", "सणासुदीचे बेसन लाडू"
        };
        applyDevanagariHeader(starters, localizedNames, "आजी", "आजी", "आई",
                "रोजचे घरगुती जेवण");
    }

    private static void applyGujaratiOverlay(List<RecipeEntity> starters) {
        String[] names = new String[] {
                "દાદીની દાળ તડકા", "ઢાબા સ્ટાઈલ દાળ ફ્રાય", "ક્રીમી દાળ મખની", "પંજાબી રાજમા મસાલા",
                "અમૃતસરી છોલે", "પંજાબી કઢી પકોડા", "મગ દાળ ખીચડી", "પાલક પનીર",
                "પનીર ભુરજી", "મટર પનીર", "બટાકા ફ્લાવર શાક", "જીરા આલુ",
                "ભીંડા મસાલા", "રીંગણનો ઓળો", "દૂધી ચણા દાળ", "મિક્સ વેજ શાક",
                "ઘઉંની ફૂલકા રોટલી", "આલુ પરાઠા", "પાલક પનીર પરાઠા", "સાદો તવા પરાઠો",
                "બાફેલા બાસમતી ભાત", "જીરા રાઈસ", "વેજ પુલાવ", "લેમન રાઈસ",
                "દહીં ભાત", "ઈડલી સાંભાર", "મસાલા ઢોસા", "રવા ઉપમા",
                "મસાલા ઓમલેટ", "પાલક ચીઝ ઓમલેટ", "ઈંડા કરી", "એગ ભુરજી",
                "એગ ફ્રાઈડ રાઈસ", "ચિકન કરી", "બટર ચિકન", "ચિકન દમ બિરયાની",
                "પેપર ચિકન", "પાલક ચિકન", "ચિકન ખીમા મટર", "રોહુ ફિશ કરી",
                "ગોવન ફિશ કરી", "તવા ફિશ ફ્રાય", "ઝીંગા કરી", "મટન કરી",
                "કડક મસાલા ચા", "આદુ એલચી ચા", "ફિલ્ટર કોફી", "કોલ્ડ કોફી",
                "મીઠી લસ્સી", "મસાલા છાશ", "શિકંજી", "હળદર દૂધ",
                "ફુદીના કોથમીર ચટણી", "નાળિયેર ચટણી", "કાકડી રાયતું", "બુંદી રાયતું",
                "મસાલા પાપડ", "બેસન લાડુ"
        };
        applyNameOverlay(starters, names, "દાદી", "નાની", "મમ્મી");
    }

    private static void applyTamilOverlay(List<RecipeEntity> starters) {
        String[] names = new String[] {
                "பாட்டி பருப்பு தட்கா", "தால் ஃப்ரை", "தால் மக்கானி", "ராஜ்மா மசாலா",
                "அமிர்தசரஸ் சோலே", "கடி பக்கோடா", "பாசிப்பருப்பு கிச்சடி", "பாலக் பனீர்",
                "பனீர் புர்ஜி", "மட்டர் பனீர்", "ஆலூ கோபி", "ஜீரா ஆலூ",
                "வெண்டைக்காய் மசாலா", "கத்திரிக்காய் பர்த்தா", "சுரைக்காய் கடலைப்பருப்பு", "மிக்ஸ் வெஜ் சப்ஜி",
                "கோதுமை புல்கா", "ஆலூ பராத்தா", "பாலக் பனீர் பராத்தா", "சாதாரண பராத்தா",
                "பாஸ்மதி சாதம்", "ஜீரா ரைஸ்", "வெஜ் புலாவ்", "எலுமிச்சை சாதம்",
                "தயிர் சாதம்", "இட்லி சாம்பார்", "மசாலா தோசை", "ரவா உப்புமா",
                "மசாலா ஆம்லெட்", "பசலைக்கீரை சீஸ் ஆம்லெட்", "முட்டை குழம்பு", "முட்டை பொடிமாஸ்",
                "முட்டை ஃப்ரைடு ரைஸ்", "கோழி குழம்பு", "பட்டர் சிக்கன்", "சிக்கன் தம் பிரியாணி",
                "பெப்பர் சிக்கன்", "பாலக் சிக்கன்", "சிக்கன் கீமா மட்டர்", "ரோகு மீன் குழம்பு",
                "கோவா மீன் குழம்பு", "தவா மீன் வறுவல்", "இறால் மசாலா", "மட்டன் குழம்பு",
                "மசாலா டீ", "இஞ்சி ஏலக்காய் டீ", "ஃபில்டர் காபி", "கோல்டு காபி",
                "இனிப்பு லஸ்ஸி", "மசாலா மோர்", "ஷிகஞ்சி", "மஞ்சள் பால்",
                "புதினா கொத்தமல்லி சட்னி", "தேங்காய் சட்னி", "வெள்ளரி ரைத்தா", "பூந்தி ரைத்தா",
                "மசாலா அப்பளம்", "கடலை மாவு லட்டு"
        };
        applyNameOverlay(starters, names, "பாட்டி", "பாட்டி", "அம்மா");
    }

    private static void applyBengaliOverlay(List<RecipeEntity> starters) {
        String[] names = new String[] {
                "ঠাকুরমার ডাল তড়কা", "ডাল ফ্রাই", "ডাল মাখানি", "রাজমা মশলা",
                "অমৃতসরি ছোলে", "কড়ি পকোড়া", "মুগ ডালের খিচুড়ি", "পালং পনির",
                "পনির ভুর্জি", "মটর পনির", "আলু ফুলকপি", "জিরা আলু",
                "ভেন্ডি মশলা", "বেগুন পোড়া ভর্তা", "লাউ ছোলার ডাল", "মিক্স ভেজ",
                "গমের ফুলকা রুটি", "আলু পরোটা", "পালং পনির পরোটা", "সাদা পরোটা",
                "বাসমতী ভাত", "জিরা রাইস", "ভেজ পোলাও", "লেমন রাইস",
                "দই ভাত", "ইডলি সাম্বার", "মশলা ধোসা", "সুজির উপমা",
                "মশলা অমলেট", "পালং চিজ অমলেট", "ডিমের কারি", "ডিমের ভুর্জি",
                "এগ ফ্রাইড রাইস", "মুরগির ঝোল", "বাটার চিকেন", "চিকেন দম বিরিয়ানি",
                "পেপার চিকেন", "পালং চিকেন", "চিকেন কিমা মটর", "রুই মাছের ঝোল",
                "গোয়া ফিশ কারি", "তাওয়া ফিশ ফ্রাই", "চিংড়ি মশলা", "মাটন কারি",
                "কড়া মশলা চা", "আদা এলাচ চা", "ফিল্টার কফি", "কোল্ড কফি",
                "মিষ্টি লস্যি", "মশলা ঘোল", "শিকঞ্জি", "হলুদ দুধ",
                "পুদিনা ধনেপাতা চাটনি", "নারকেল চাটনি", "শসার রায়তা", "বুঁদিয়া রায়তা",
                "মশলা পাঁপড়", "বেসনের লাড্ডু"
        };
        applyNameOverlay(starters, names, "ঠাকুরমা", "দিদিমা", "মা");
    }

    private static void applyDevanagariHeader(
            List<RecipeEntity> starters, String[] names,
            String dadi, String nani, String mom,
            String defaultOccasion) {
        for (int i = 0; i < starters.size() && i < names.length; i++) {
            RecipeEntity r = starters.get(i);
            r.setOriginalName(r.getName());
            r.setName(names[i]);
            r.setOccasion(defaultOccasion);
            if ("Dadi".equals(r.getChef())) r.setChef(dadi);
            else if ("Nani".equals(r.getChef())) r.setChef(nani);
            else if ("Mom".equals(r.getChef())) r.setChef(mom);
        }
    }

    private static void applyNameOverlay(
            List<RecipeEntity> starters, String[] names,
            String dadi, String nani, String mom) {
        for (int i = 0; i < starters.size() && i < names.length; i++) {
            RecipeEntity r = starters.get(i);
            r.setOriginalName(r.getName());
            r.setName(names[i]);
            if ("Dadi".equals(r.getChef())) r.setChef(dadi);
            else if ("Nani".equals(r.getChef())) r.setChef(nani);
            else if ("Mom".equals(r.getChef())) r.setChef(mom);
        }
    }
}
