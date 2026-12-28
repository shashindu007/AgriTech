# Crop photos (ATC-023)

A farmer can add photos to a crop, to its farm work (also fertilizer) and to its harvests, each with a short
caption. Longer text goes into the notes of the record. Costs have no photos.

## Rules

- At most 3 photos for the crop itself, for each piece of work and for each harvest.
- Only the farmer of the crop sees them. Buyers never do. An administrator can open a file by its ID, as with every
  upload, but there is no page for it.
- A finished crop, or a crop on a removed plot, keeps its photos, but they cannot be changed.
- The upload service checks the photo and removes the place where it was taken. See [uploads.md](uploads.md).

## Endpoints

All are for farmers only. The crop of another farmer is a 404.

| Request | What it does |
|---|---|
| `GET /api/crops/crop-cycles/{cycleId}/photos` | All photos of the crop and its records, the oldest first |
| `POST /api/crops/crop-cycles/{cycleId}/photos` | Adds an uploaded `CROP_PHOTO`: `fileId`, `caption`, and `activityId` or `harvestId`. Without both, it is a photo of the crop itself |
| `DELETE /api/crops/crop-cycles/{cycleId}/photos/{photoId}` | Takes the photo off the record |

`409` means that the crop is finished or the record already has 3 photos.

## How it works

- Table `record_photos`. The crop row is locked during a change, so two requests at the same moment cannot save a
  fourth photo.
- The website uploads the photo first. "Save photo" works only after the upload is finished, so no photo is lost.
- After a photo is removed, the website also deletes the file. If that fails, the file stays private in the storage.

Code: `RecordPhotoService` in the crops module, and `RecordPhotos.tsx` in `features/crops`.
