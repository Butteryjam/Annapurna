# Annapurna Database & API Reference

This document describes the Room database schema, entity relationships, DAO operations, and database migration history used by Annapurna.

## 1. Database Overview

| Property | Value |
|---|---|
| Database name | `annapurna_database` |
| Database version | `16` |
| Persistence library | Android Room |
| Schema export | Enabled |
| Architecture | MVVM |
| Database class | `AppDatabase` |
| Storage | Local SQLite database |

The database is registered through `AppDatabase.getInstance(Context)`, which provides a singleton database instance using `Room.databaseBuilder`.

All registered migrations are supplied through `ALL_MIGRATIONS`.

### Registered entities

| Entity | SQLite table |
|---|---|
| `RecipeEntity` | `recipes` |
| `MealPlanEntity` | `meal_plans` |
| `GroceryItemEntity` | `grocery_items` |
| `PantryItemEntity` | `pantry_items` |
| `RecipeLabelEntity` | `recipe_labels` |
| `RecipeLabelCrossRef` | `recipe_label_cross_ref` |

### DAO accessors

`AppDatabase` exposes five abstract DAO accessors:

- `recipeDao()`
- `groceryDao()`
- `mealPlanDao()`
- `pantryDao()`
- `recipeLabelDao()`

## 2. Entity Reference

The following sections describe the entity fields and Room annotations defined in the application source.

### 2.1 RecipeEntity

**Table:** `recipes`

Stores recipe information, cooking instructions, nutritional information, video metadata, and cooking statistics.

**Primary key**

| Field | Type | Configuration |
|---|---|---|
| `id` | `int` | Auto-generated primary key |

**Columns**

| Field | Java type | Description |
|---|---|---|
| `name` | `String` | Recipe name |
| `chef` | `String` | Recipe author or chef |
| `category` | `String` | Recipe category |
| `secretTip` | `String` | Special cooking tip |
| `occasion` | `String` | Associated occasion |
| `cookingNotes` | `String` | Additional cooking notes |
| `videoPath` | `String` | Local video path |
| `videoSource` | `String` | Video source identifier |
| `thumbnailUrl` | `String` | Video thumbnail URL |
| `ingredients` | `String` | Ingredient information |
| `instructions` | `String` | Cooking instructions |
| `calories` | `String` | Calorie information |
| `protein` | `String` | Protein information |
| `carbs` | `String` | Carbohydrate information |
| `fats` | `String` | Fat information |
| `difficulty` | `String` | Recipe difficulty |
| `fiber` | `String` | Fiber information |
| `sugar` | `String` | Sugar information |
| `sodium` | `String` | Sodium information |
| `saturatedFat` | `String` | Saturated fat information |
| `servingWeightGrams` | `String` | Serving weight |
| `nutritionSource` | `String` | Nutritional data source |
| `sourceLanguage` | `String` | Original content language |
| `originalName` | `String` | Original recipe name |
| `originalIngredients` | `String` | Original ingredients |
| `originalInstructions` | `String` | Original instructions |
| `cookware` | `String` | Required cookware |
| `dietaryTags` | `String` | Dietary tags |
| `yieldText` | `String` | Recipe yield description |
| `videoPlaybackPosition` | `long` | Saved video playback position |
| `isFavorite` | `boolean` | Favorite status |
| `prepTimeMinutes` | `int` | Preparation time |
| `cookTimeMinutes` | `int` | Cooking time |
| `servings` | `int` | Base serving count |
| `introSkipSeconds` | `int` | Video introduction skip duration |
| `cookCount` | `int` | Number of cooking sessions |
| `lastCookedAtMillis` | `long` | Last cooked timestamp in milliseconds |

**Indexes**

- `category`
- `isFavorite`
- `name`
- `chef`

**Important implementation notes**

- `servings` uses `RecipeScalerUtil.DEFAULT_BASE_SERVINGS` as its initial/default fallback.
- `videoSource` defaults to `LinkParserUtil.SOURCE_LOCAL`.
- Setters normalize prep and cooking times to the supported range of 0–10080 minutes.
- Serving counts are normalized to a positive value with a maximum of 50.
- Cooking statistics and intro skip duration are normalized to non-negative values.
- `labelNames` is an `@Ignore` field initialized with an `ArrayList`. It is not persisted as a Room column. Label associations are stored in `recipe_label_cross_ref`.

### 2.2 MealPlanEntity

**Table:** `meal_plans`

Stores recipes assigned to weekly meal slots.

**Primary key**

| Field | Type | Configuration |
|---|---|---|
| `id` | `int` | Auto-generated primary key |

**Columns**

| Field | Java type | Description |
|---|---|---|
| `weekStartDate` | `String` | Monday-based week start date |
| `dayOfWeek` | `int` | Day identifier |
| `mealType` | `int` | Meal slot identifier |
| `recipeId` | `int` | Referenced recipe ID |
| `recipeName` | `String` | Stored recipe name |

`weekStartDate` has the Room default value `'1970-01-05'` in the entity declaration. New instances initialize it using `MealPlanWeekUtil.getCurrentWeekStartDate()`.

**Indexes and constraints**

- Unique composite index on `weekStartDate`, `dayOfWeek`, and `mealType`.
- Index on `dayOfWeek`.
- Index on `recipeId`.
- Foreign key: `recipeId` references `recipes.id`.
- Foreign-key delete behavior: `CASCADE`.

The unique index ensures that a weekly meal slot cannot have multiple entries with the same week, day, and meal type.

The source comments describe the supported day values as Monday through Sunday and meal types as Breakfast, Lunch, Snacks, and Dinner.

### 2.3 GroceryItemEntity

**Table:** `grocery_items`

Stores grocery shopping list entries.

| Field | Java type | Configuration / description |
|---|---|---|
| `id` | `int` | Auto-generated primary key |
| `name` | `String` | Grocery item name |
| `source` | `String` | Origin, such as recipe name, Weekly Plan, or Manual |
| `isPurchased` | `boolean` | Purchase status |
| `timestamp` | `long` | Creation timestamp in milliseconds |

**Indexes**

- Index on `isPurchased`.

The default constructor initializes the timestamp using the current time. The parameterized constructor initializes the purchased status to `false`.

### 2.4 PantryItemEntity

**Table:** `pantry_items`

Stores pantry inventory and expiry information.

| Field | Java type | Configuration / description |
|---|---|---|
| `id` | `int` | Auto-generated primary key |
| `name` | `String` | Pantry item name |
| `quantity` | `String` | Stored quantity |
| `isAvailable` | `boolean` | Availability status |
| `expiryDateMillis` | `Long` | Nullable expiry timestamp in milliseconds |

**Indexes**

- Index on `expiryDateMillis`.

The expiry timestamp represents the local start of the expiry date in milliseconds. A `null` value indicates that no expiry date has been set.

The default constructor initializes `isAvailable` to `true`.

### 2.5 RecipeLabelEntity

**Table:** `recipe_labels`

Stores reusable labels that can be associated with recipes.

| Field | Java type | Configuration / description |
|---|---|---|
| `id` | `int` | Auto-generated primary key |
| `name` | `String` | Label name |

**Indexes and constraints**

- Unique index on `name`.
- `name` uses `ColumnInfo.NOCASE` collation.

The unique index and collation provide case-insensitive label-name uniqueness.

### 2.6 RecipeLabelCrossRef

**Table:** `recipe_label_cross_ref`

Implements the many-to-many relationship between recipes and labels.

| Field | Java type | Configuration / description |
|---|---|---|
| `recipeId` | `int` | References `recipes.id` |
| `labelId` | `int` | References `recipe_labels.id` |

**Primary key**

Composite primary key: `(recipeId, labelId)`.

**Foreign keys**

| Column | Parent table | Parent column | Delete behavior |
|---|---|---|---|
| `recipeId` | `recipes` | `id` | CASCADE |
| `labelId` | `recipe_labels` | `id` | CASCADE |

**Indexes**

- Index on `labelId`.

The composite primary key prevents duplicate associations between the same recipe and label.

## 3. Entity Relationships

The database contains the following relationships:

### Recipe and meal plan

- One recipe can be referenced by multiple meal plan entries.
- Each meal plan entry references a recipe through `recipeId`.
- Deleting a recipe cascades to its associated meal plan entries.

### Recipe and labels

- Recipes and labels have a many-to-many relationship.
- `RecipeLabelCrossRef` stores the associations.
- Both foreign keys use cascade deletion.
- The composite primary key prevents duplicate recipe-label associations.

### Grocery and pantry

- Grocery items and pantry items are stored independently.
- Their entity declarations do not define foreign-key relationships with recipes or meal plans.

### Relationship overview

```mermaid
erDiagram
    recipes ||--o{ meal_plans : "recipeId"
    recipes ||--o{ recipe_label_cross_ref : "recipeId"
    recipe_labels ||--o{ recipe_label_cross_ref : "labelId"

    recipes {
        int id PK
        string name
        string category
        boolean isFavorite
    }

    meal_plans {
        int id PK
        string weekStartDate
        int dayOfWeek
        int mealType
        int recipeId FK
        string recipeName
    }

    recipe_labels {
        int id PK
        string name UK
    }

    recipe_label_cross_ref {
        int recipeId PK,FK
        int labelId PK,FK
    }

    grocery_items {
        int id PK
        string name
        string source
        boolean isPurchased
    }

    pantry_items {
        int id PK
        string name
        string quantity
        boolean isAvailable
        long expiryDateMillis
    }
```

## 4. DAO API Reference

The following reference lists the DAO methods, Java return types, parameters, and relevant implementation behavior.

### 4.1 RecipeDao

Provides recipe CRUD, search, filtering, and favorite operations.

| Method | Return type | Behavior |
|---|---|---|
| `insertNewRecipe(RecipeEntity recipe)` | `long` | Inserts using IGNORE conflict strategy |
| `insertRecipe(RecipeEntity recipe)` | `long` | Transactional insert-or-update; returns resulting ID |
| `updateRecipe(RecipeEntity recipe)` | `void` | Updates a recipe |
| `deleteRecipe(RecipeEntity recipe)` | `void` | Deletes a recipe |
| `getAllRecipes()` | `LiveData<List<RecipeEntity>>` | Retrieves recipes ordered by descending ID |
| `getAllRecipesList()` | `List<RecipeEntity>` | Direct list, ordered by descending ID |
| `getRecipeIdentities()` | `List<RecipeIdentity>` | Returns ID, name, and chef projections |
| `searchRecipesFts(String query)` | `List<RecipeEntity>` | LIKE search across name, ingredients, and instructions |
| `deleteRecipesByIds(List<Integer> recipeIds)` | `void` | Deletes recipes by IDs |
| `getRecipeById(int id)` | `LiveData<RecipeEntity>` | Observable lookup by ID |
| `getRecipeByIdDirect(int id)` | `RecipeEntity` | Direct lookup by ID |
| `recipeExists(int id)` | `boolean` | Checks whether a recipe exists |
| `getUniqueChefs()` | `LiveData<List<String>>` | Returns distinct non-empty chef names |
| `updateFavoriteStatus(int id, boolean isFavorite)` | `void` | Sets favorite status |
| `toggleFavoriteStatus(int id)` | `int` | Toggles favorite status; returns affected row count |
| `getFavoriteRecipesCount()` | `int` | Counts favorite recipes |
| `searchRecipes(String query, String category)` | `LiveData<List<RecipeEntity>>` | Searches name/chef with optional category filtering |

`searchRecipesFts()` uses SQL `LIKE`; it does not query a Room FTS virtual table. `searchRecipes()` supports an empty query and the `All` category.

`insertRecipe()` first attempts an IGNORE insert. If insertion is ignored, it updates the existing recipe instead of replacing the parent row.

### 4.2 MealPlanDao

Manages weekly schedules and recipe assignments.

| Method | Return type | Behavior |
|---|---|---|
| `getMealPlansForWeekLive(String weekStartDate)` | `LiveData<List<MealPlanEntity>>` | Observable plans for a week |
| `getAllMealPlansList()` | `List<MealPlanEntity>` | Direct list of all plans |
| `getMealPlansForWeek(String weekStartDate)` | `List<MealPlanEntity>` | Plans for a selected week |
| `getMealPlansForDay(String weekStartDate, String dayOfWeek)` | `List<MealPlanEntity>` | Plans for a selected day in a week |
| `getMealPlan(String weekStartDate, String dayOfWeek, String mealType)` | `MealPlanEntity` | Retrieves one matching slot |
| `getMealPlansByRecipeId(int recipeId)` | `List<MealPlanEntity>` | Plans referencing a recipe |
| `getPlannedDayNames(String weekStartDate)` | `List<DayRecipeName>` | Day and recipe-name projection |
| `recipeExists(int recipeId)` | `boolean` | Checks recipe existence |
| `insertIfRecipeExists(MealPlanEntity plan)` | `boolean` | Transactionally inserts only if its recipe exists |
| `restoreExistingMealPlans(List<MealPlanEntity> plans)` | `void` | Transactionally restores valid plans |
| `replaceWeekWithExistingPlans(String weekStartDate, List<MealPlanEntity> plans)` | `void` | Replaces a week and skips plans with missing recipes |
| `insertOrUpdateMealPlan(MealPlanEntity mealPlan)` | `long` | Inserts using REPLACE |
| `insertMealPlans(List<MealPlanEntity> mealPlans)` | `void` | Bulk insert using REPLACE |
| `deleteMealPlan(String weekStartDate, String dayOfWeek, String mealType)` | `void` | Deletes one weekly slot |
| `deleteMealPlansForWeek(String weekStartDate)` | `void` | Deletes all plans for a week |
| `deleteMealPlansByRecipeId(int recipeId)` | `void` | Deletes plans for one recipe |
| `deleteMealPlansByRecipeIds(List<Integer> recipeIds)` | `void` | Deletes plans for multiple recipes |
| `updateRecipeNameForMealPlans(int recipeId, String recipeName)` | `void` | Updates stored recipe names |
| `clearAllMealPlans()` | `void` | Deletes all meal plan entries |

The transactional restore methods check recipe existence before inserting, protecting against stale snapshots that reference deleted recipes.

### 4.3 GroceryDao

Manages grocery items, purchase status, and duplicate prevention.

| Method | Return type | Behavior |
|---|---|---|
| `getAllGroceryItems()` | `LiveData<List<GroceryItemEntity>>` | All items ordered by purchase status and descending ID |
| `getAllGroceryItemsList()` | `List<GroceryItemEntity>` | Direct list with the same ordering |
| `getPurchasedItems()` | `List<GroceryItemEntity>` | Purchased items |
| `getUnpurchasedItems()` | `List<GroceryItemEntity>` | Unpurchased items |
| `getUnpurchasedNames()` | `List<String>` | Names of unpurchased items |
| `getNames()` | `List<String>` | Names of all grocery items |
| `hasUnpurchasedName(String name)` | `boolean` | Checks trimmed, case-insensitive name equality |
| `insertGroceryItem(GroceryItemEntity item)` | `long` | Inserts using REPLACE |
| `insertGroceryItemIfAbsent(GroceryItemEntity item)` | `boolean` | Transactionally avoids duplicate unpurchased names |
| `insertGroceryItems(List<GroceryItemEntity> items)` | `void` | Bulk insert using REPLACE |
| `updateGroceryItem(GroceryItemEntity item)` | `void` | Updates an item |
| `updatePurchasedStatus(int id, boolean isPurchased)` | `void` | Updates purchase status |
| `deleteGroceryItem(GroceryItemEntity item)` | `void` | Deletes one item |
| `deletePurchasedItems()` | `void` | Deletes purchased entries |
| `deleteAllGroceryItems()` | `void` | Deletes all grocery entries |

Duplicate-name checks use Java `trim()` and `equalsIgnoreCase()`, preserving Unicode case-insensitive matching rather than relying on SQLite NOCASE.

### 4.4 PantryDao

Manages pantry inventory, availability, quantities, and expiry dates.

| Method | Return type | Behavior |
|---|---|---|
| `getAllPantryItems()` | `LiveData<List<PantryItemEntity>>` | All items ordered by availability and descending ID |
| `getAvailablePantryItemsList()` | `List<PantryItemEntity>` | Retrieves available items |
| `getAllPantryItemsList()` | `List<PantryItemEntity>` | Direct list of all items |
| `getNames()` | `List<String>` | Names of pantry items |
| `getIds()` | `List<Integer>` | IDs of pantry items |
| `getExpiredItems(long startOfTodayMillis)` | `List<PantryItemEntity>` | Items expiring before the start of today |
| `hasName(String name)` | `boolean` | Checks trimmed, case-insensitive name equality |
| `getExpiringPantryItemsList(long thresholdMillis)` | `List<PantryItemEntity>` | Available items expiring on or before the threshold |
| `insertPantryItem(PantryItemEntity item)` | `long` | Inserts using REPLACE |
| `insertPantryItemIfAbsent(PantryItemEntity item)` | `boolean` | Transactionally avoids duplicate names |
| `findPantryItem(int id)` | `PantryItemEntity` | Finds an item by ID |
| `updateQuantity(int id, String quantity)` | `int` | Updates quantity; returns affected row count |
| `insertPantryItems(List<PantryItemEntity> items)` | `void` | Bulk insert using REPLACE |
| `updatePantryItem(PantryItemEntity item)` | `void` | Updates an item |
| `deletePantryItem(PantryItemEntity item)` | `void` | Deletes one item |
| `deleteExpiredItems(long startOfTodayMillis)` | `void` | Deletes items expiring before the start of today |
| `deleteAllPantryItems()` | `void` | Deletes all pantry entries |

Expiry comparisons use a strict `< startOfTodayMillis` condition for expired items. Items expiring today are therefore not deleted by this operation. The expiring-items query uses `<= thresholdMillis` and orders results by expiry timestamp and ID.

### 4.5 RecipeLabelDao

Manages labels and recipe-label associations.

| Method | Return type | Behavior |
|---|---|---|
| `getAllLabels()` | `LiveData<List<RecipeLabelEntity>>` | Labels ordered by name using NOCASE collation |
| `getAllLabelsList()` | `List<RecipeLabelEntity>` | Direct list with the same ordering |
| `getLabelByName(String name)` | `RecipeLabelEntity` | Case-insensitive label lookup |
| `insertLabel(RecipeLabelEntity label)` | `long` | Inserts using IGNORE |
| `updateLabel(RecipeLabelEntity label)` | `void` | Updates a label |
| `deleteLabel(RecipeLabelEntity label)` | `void` | Deletes a label entity |
| `deleteLabelById(int labelId)` | `void` | Deletes by label ID |
| `getAllCrossRefs()` | `LiveData<List<RecipeLabelCrossRef>>` | Observable list of associations |
| `getAllCrossRefsList()` | `List<RecipeLabelCrossRef>` | Direct list of associations |
| `getLabelsForRecipe(int recipeId)` | `LiveData<List<RecipeLabelEntity>>` | Associated labels via INNER JOIN |
| `getLabelsForRecipeList(int recipeId)` | `List<RecipeLabelEntity>` | Direct list of associated labels |
| `insertCrossRefs(List<RecipeLabelCrossRef> crossRefs)` | `void` | Inserts associations using IGNORE |
| `getCrossRefsForRecipe(int recipeId)` | `List<RecipeLabelCrossRef>` | Retrieves associations for a recipe |
| `restoreCrossRefIfLabelExists(int recipeId, int labelId)` | `void` | Inserts association only if the label exists |
| `deleteCrossRefsForRecipe(int recipeId)` | `void` | Deletes associations for a recipe |
| `copyCrossRefs(int fromRecipeId, int toRecipeId)` | `void` | Copies associations using INSERT OR IGNORE |
| `moveCrossRefs(int oldLabelId, int newLabelId)` | `void` | Updates label references using UPDATE OR IGNORE |

Label lookups and ordering use case-insensitive comparison. The restore operation does not recreate a label that no longer exists.
## 5. Database Configuration and Migrations

The database is declared in `AppDatabase` with:

- Six registered entities.
- Database version `16`.
- `exportSchema = true`.
- A singleton instance created using `Room.databaseBuilder`.
- Registered migrations passed through `ALL_MIGRATIONS`.

### Migration history

The following migrations are registered in the source:

| Migration | Schema change |
|---|---|
| 5 → 6 | Adds `recipes.servings` as a non-null INTEGER with default `2`. |
| 6 → 7 | Creates `recipe_labels` and `recipe_label_cross_ref`, including their keys and indexes. |
| 7 → 8 | Adds `pantry_items.expiryDateMillis`. |
| 8 → 9 | Adds indexes on recipe category and favorite status. |
| 9 → 10 | Adds recipe name/chef indexes and grocery purchase-status index. |
| 10 → 11 | Adds nutritional, provenance, original-content, cookware, dietary, yield, and intro-skip fields to recipes. |
| 11 → 12 | Adds `cookCount` and `lastCookedAtMillis` to recipes. |
| 12 → 13 | Adds `meal_plans.weekStartDate`, deduplicates existing weekly slots, and creates the unique weekly-slot index. |
| 13 → 14 | Adds the pantry expiry-date index. |
| 14 → 15 | Repairs the pantry expiry-date index. |
| 15 → 16 | Rebuilds `meal_plans` to add its recipe foreign key with CASCADE deletion and restores the required indexes. |

The migrations are registered in `ALL_MIGRATIONS` in the order required for migration execution.

**Migration coverage note:** The inspected migration array begins at version 5. This document therefore describes the registered migrations from version 5 to version 16 and does not claim a complete upgrade path from earlier versions.

### Database maintenance

`AppDatabase.performDatabaseMaintenance()` performs a SQLite WAL checkpoint using `FULL`.

## 6. Implementation Notes

- `LiveData` DAO methods support observable database updates, while direct list methods return query results directly.
- `REPLACE` and `IGNORE` conflict strategies are used selectively by the DAOs; refer to the individual method descriptions above.
- Recipe labels are persisted through a dedicated label table and cross-reference table, not through `RecipeEntity.labelNames`.
- Meal plan integrity is protected by a recipe foreign key and a unique weekly-slot index.
- Grocery and pantry duplicate checks use Java-side trimmed, case-insensitive name comparisons in their default DAO methods.
- Pantry expiry operations compare timestamps against the start of the current day supplied by the caller.
- The database is designed for local persistence; the entities and DAOs documented here describe the Room storage layer.

## 7. Source Files

The reference is based on the following application source files:

- `app/src/main/java/com/example/annapurna/AppDatabase.java`
- `app/src/main/java/com/example/annapurna/RecipeEntity.java`
- `app/src/main/java/com/example/annapurna/MealPlanEntity.java`
- `app/src/main/java/com/example/annapurna/GroceryItemEntity.java`
- `app/src/main/java/com/example/annapurna/PantryItemEntity.java`
- `app/src/main/java/com/example/annapurna/RecipeLabelEntity.java`
- `app/src/main/java/com/example/annapurna/RecipeLabelCrossRef.java`
- `app/src/main/java/com/example/annapurna/RecipeDao.java`
- `app/src/main/java/com/example/annapurna/MealPlanDao.java`
- `app/src/main/java/com/example/annapurna/GroceryDao.java`
- `app/src/main/java/com/example/annapurna/PantryDao.java`
- `app/src/main/java/com/example/annapurna/RecipeLabelDao.java`

---

*This document describes the implementation inspected in the repository. Update it whenever the Room entities, DAO APIs, or database migrations change.*
