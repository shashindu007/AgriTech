# Master lists: crops, varieties, districts and units

Owner: Gayash. Story ATC-098 ("As an administrator, I want to manage master lists so that data
entry is consistent for all users").

Every form that asks for a crop, variety, district or unit uses these lists. Never type a list
into a screen or a Java class: read it from the API below.

## Rules

- **Nothing is deleted.** An administrator deactivates an item instead. A deactivated item is not
  offered in new forms, but old records (crop cycles, prices, listings) still show its name.
- **Names in three languages.** `nameEn` and `nameSi` are required in Release 1 (except for
  varieties, where only `nameEn` is required, because names like "Bg 360" are the same in every
  language). `nameTa` may be empty: then show the English name with the "Not yet available in
  Tamil" label (docs/rules/frontend.md).
- **Districts and units are fixed lists.** Only their names and the active flag can change.
  Their IDs, unit codes, kinds and factors never change, because other tables store them.
- **No invented crops.** There are no crop rows in the migrations. Administrators add the real
  crops through the admin screen.

## Read the lists (any signed-in user)

| Endpoint | Returns |
|----------|---------|
| `GET /api/crops/crops` | Active crops, by English name |
| `GET /api/crops/crops/{cropId}` | One crop, **also when deactivated** (use this to show an old record) |
| `GET /api/crops/crops/{cropId}/varieties` | Active varieties of a crop |
| `GET /api/shared/districts` | Active districts, in their fixed order |
| `GET /api/shared/units` | Active units, grouped by kind |

## Change the lists (administrators only)

All under `/api/admin/master-lists`. Each list has `GET` (also deactivated items),
`PUT /{id}` (change), and `POST /{id}/deactivate` and `POST /{id}/activate`.
Crops (`POST /crops`) and varieties (`POST /crops/{cropId}/varieties`) can also be added.

| Answer | When |
|--------|------|
| `400 VALIDATION_FAILED` | A required name is missing or too long |
| `400 BAD_REQUEST` | The default unit does not exist or is deactivated |
| `404` | The crop, variety, district or unit does not exist |
| `409` | Another crop (or another variety of the same crop) has the same English name. Upper and lower case count as the same |

## From Java (other modules)

- Crops and varieties: inject `lk.agritech.connect.crops.CropsApi`. Only the crops module writes
  the `crops` and `crop_varieties` tables.
- Districts and units: inject `lk.agritech.connect.shared.masterdata.MasterDataService`.
- When a new record chooses an item, check that it is active (for units:
  `MasterDataService.isActiveUnit(id)`). Old records keep whatever they chose.

## Database

`is_active` on all four tables, and `name_si` / `name_ta` on `crop_varieties`, are not in the
ER diagram. The team agreed to add them for ATC-098 (Dec 2026):
`V202612081900__shared_add_is_active_to_districts_and_units.sql` and
`V202612081901__crops_add_master_list_columns.sql`.
