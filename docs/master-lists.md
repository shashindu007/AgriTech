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
- **Names are unique, in any case.** "Carrot" and "carrot" cannot both exist, and two varieties
  of one crop cannot share a name. The API answers `409` for a name that is taken. Database
  indexes on `lower(...)` make this hold even when two administrators save at the same moment.

## Not in these lists (on purpose)

ATC-098 also names product categories and price types. Neither is managed here:

- **Product categories** belong to input shop listings (Epic 10, Release 2). They come with the
  `inputshop` module.
- **Price types** (`WHOLESALE`, `RETAIL`, `PRODUCER`) are a fixed list: the `PriceType` enum and
  a database check. The price rules depend on each value, so an administrator must not add or
  remove one.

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

## In the website

**Admin screen:** `/admin/master-lists` (`frontend/src/features/admin`). Chips switch between
Crops, Districts and Units (`?list=units` opens a list directly). A crop row opens its varieties.
The menu has no link yet, and the page has no role guard yet (sign-in work, ATC-009). The server
already refuses everyone who is not an administrator.

**Drop-downs for your forms:** `CropSelect`, `DistrictSelect` and `UnitSelect` from
`components/form`. They show only active rows, in the screen's language, sorted by that name.
The value is the row id as text (`""` for no choice). They work with React Hook Form like `Select`:

```tsx
import { CropSelect, UnitSelect } from '../../../components/form'

<CropSelect label={t('harvest.crop')} error={errors.cropId?.message} {...register('cropId')} />
<UnitSelect label={t('harvest.unit')} kind="WEIGHT" {...register('unitId')} />
```

- `kind` on `UnitSelect` limits it to `AREA`, `WEIGHT`, `VOLUME` or `COUNT`.
- `placeholder` changes the empty first choice (default "Choose…").
- To show the name of a row in a list (not a form), use `nameIn(row, i18n.language)` from
  `lib/names.ts`: it falls back to English when the translation is empty.
- An old record whose crop was deactivated is not in the drop-down. Show its name from the record
  (or `GET /api/crops/crops/{cropId}`), not from the list.

## From Java (other modules)

- Crops and varieties: inject `lk.agritech.connect.crops.CropsApi`. Only the crops module writes
  the `crops` and `crop_varieties` tables.
- Districts and units: inject `lk.agritech.connect.shared.masterdata.MasterDataService`.
- When a new record chooses an item, check that it is active (for units:
  `MasterDataService.isActiveUnit(id)`). Old records keep whatever they chose.

## Database

`is_active` on all four tables, and `name_si` / `name_ta` on `crop_varieties`, are not in the
ER diagram. The team agreed to add them for ATC-098 (Dec 2026):
`V202612190119__shared_add_is_active_to_districts_and_units.sql` and
`V202612190120__crops_add_master_list_columns.sql`.
