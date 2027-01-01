# Backup and Restore Format

Annapurna exports a full backup as either a UTF-8 JSON document or a ZIP
archive. The current full-backup format version is **3**. The exporter and
importer are implemented in `BackupHelper`.

## Full-backup JSON

A JSON backup is a single object with these top-level fields:

| Field | Type | Description |
| --- | --- | --- |
| `version` | integer | Backup format version; current exports use `3`. |
| `appName` | string | Exporting application name (`Annapurna`). |
| `recipes` | array of objects | Recipe records. See [Recipe fields](#recipe-fields). |
| `mealPlans` | array of objects | Planned recipe slots. |
| `groceryItems` | array of objects | Grocery list entries. |
| `pantryItems` | array of objects | Pantry inventory entries. |
| `labels` | array of strings | Recipe label names. |

The importer reads `version` as metadata; it does not currently enforce a
strict version match.

Example (values shortened for readability):

```json
{
  "version": 3,
  "appName": "Annapurna",
  "recipes": [
    {
      "name": "Masala Chai",
      "chef": "Aaji",
      "category": "Beverages",
      "ingredients": "Tea, milk, spices",
      "instructions": "Simmer and strain",
      "servings": 2,
      "isFavorite": true,
      "labels": ["Family"]
    }
  ],
  "mealPlans": [
    {
      "dayOfWeek": "Monday",
      "mealType": "Breakfast",
      "recipeId": 1,
      "recipeName": "Masala Chai"
    }
  ],
  "groceryItems": [
    {
      "name": "Tea",
      "source": "Masala Chai",
      "isPurchased": false
    }
  ],
  "pantryItems": [
    {
      "name": "Tea",
      "quantity": "1 pack",
      "isAvailable": true,
      "expiryDateMillis": 1800000000000
    }
  ],
  "labels": ["Family"]
}
```

### Recipe fields

The exporter writes every field below for each recipe. String values without
data are written as empty strings.

| Field | Type | Description |
| --- | --- | --- |
| `name`, `chef`, `category` | string | Recipe name, credited cook, and category. |
| `secretTip`, `occasion`, `cookingNotes` | string | Recipe notes and occasion metadata. |
| `ingredients`, `instructions` | string | Ingredient list and preparation steps. |
| `calories`, `protein`, `carbs`, `fats`, `fiber`, `sugar`, `sodium`, `saturatedFat`, `servingWeightGrams` | string | Nutrition values. |
| `nutritionSource` | string | Source of nutrition information. |
| `sourceLanguage`, `originalName`, `originalIngredients`, `originalInstructions` | string | Original-language metadata retained with translated imports. |
| `cookware`, `dietaryTags`, `yieldText` | string | Cookware, dietary, and yield metadata. |
| `introSkipSeconds` | integer | Suggested video intro skip position. |
| `cookCount` | integer | Number of recorded cooks. |
| `lastCookedAtMillis` | integer | Last-cooked timestamp in milliseconds. |
| `prepTimeMinutes`, `cookTimeMinutes` | integer | Preparation and cooking durations. |
| `difficulty` | string | Difficulty label. |
| `servings` | integer | Base serving count. |
| `isFavorite` | boolean | Favorite state. |
| `videoPath`, `videoSource`, `thumbnailUrl` | string | Video and thumbnail references or ZIP-relative media paths. |
| `videoPlaybackPosition` | integer | Saved video position in milliseconds. |
| `labels` | array of strings | Labels assigned to the recipe. |

### Other record fields

| Collection | Fields |
| --- | --- |
| `mealPlans` | `dayOfWeek` (string), `mealType` (string), `recipeId` (integer), `recipeName` (string) |
| `groceryItems` | `name` (string), `source` (string), `isPurchased` (boolean) |
| `pantryItems` | `name` (string), `quantity` (string), `isAvailable` (boolean), `expiryDateMillis` (integer, optional) |

## Portable ZIP

A full ZIP backup contains:

| Entry | Contents |
| --- | --- |
| `backup.json` | The full-backup JSON described above. Required for restore. |
| `recipe_photos/<filename>` | App-owned local recipe photos, when available. |
| `recipe_videos/<filename>` | App-owned local recipe videos when the user chooses the ZIP-with-videos export option. |

Media referenced by a recipe is stored in the matching ZIP directory and the
recipe's `thumbnailUrl` or `videoPath` points to that ZIP entry when the
app-owned media file is available for export. Photos are included in ZIP
exports when available. Local videos are included only when the video-inclusive
option is selected. External web links remain references; they are not
downloaded into the archive.

Plain JSON backups do not embed media files. A local photo or video referenced
by a JSON backup therefore is not made portable by that export.

## Restore and compatibility

The importer accepts the current full-backup object and legacy JSON whose
top-level value is an array of recipes. Older full-backup objects may omit
collections; missing recipe fields use importer defaults. A recipe needs a
non-empty `name` and `chef` to be restored.

ZIP restore validates entry paths and applies size and archive limits:

| Limit | Maximum |
| --- | ---: |
| ZIP entries | 500 |
| `backup.json` | 16 MiB |
| Each photo entry | 25 MiB |
| Each video entry | 250 MiB |
| Total uncompressed archive data | 512 MiB |
| Compression ratio | 100:1 for archives exceeding 10 MiB uncompressed |

Absolute and path-traversal entry names are rejected. Plain JSON input is limited to 16,777,216 decoded characters.

## Single-recipe JSON

The separate **single recipe JSON** export is a lightweight flat object, not a
full-backup object. It contains only `name`, `chef`, `category`, `ingredients`,
and `instructions`; it has no backup version, collections, or embedded media.
