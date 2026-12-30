# Uploaded photos (ATC-101)

One safe way to upload photos, for every module. Code: `backend/.../shared/storage` and
`frontend/src/components/files`. Owner: Winuka.

## What happens to a photo

1. The website sends the photo as soon as it is chosen and gets a `fileId`.
2. The server checks the size (at most 5 MB), the real type from the first bytes (JPEG or PNG, whatever the name
   says) and the number of pixels.
3. It makes a **new** JPEG from the pixels: the right way up, at most 2048 pixels on the longest side. The place
   where the photo was taken (GPS) and everything else in the file are left behind.
4. It is stored under a random name. There is no public address. A photo is seen only through a link that works
   for 10 minutes.

PDF is not accepted. A PDF cannot be made new like a photo, so it needs a virus scanner first. Until the team chooses
one, people upload a photo of their document. `files.scan_status` is ready for it: a file is hidden until it is `CLEAN`.

## Use it in a module

Website, in a form:

```tsx
import { FileUpload } from '../../../components/files'

<FileUpload
  label={t('form.photos')}
  purpose="LISTING_PHOTO"
  value={photoIds}
  onChange={setPhotoIds}
  onUploadingChange={setUploading}
  max={3}
/>
```

Send the IDs with the form. Turn off the save button while `uploading` is true, or the photo is left out. `StoredPhoto` shows one saved photo of the signed-in user (administrators: of anybody).

Server:

```java
// 1. Before saving: the files must be this user's own, and uploaded for this purpose
this.files.checkOwned(request.photoIds(), userId, FilePurpose.LISTING_PHOTO, "photoIds");

// 2. Save the IDs in a table of your module, with a foreign key to files (id)

// 3. To show a photo: check with your own rules who may see it, then ask for a link
Optional<FileLink> link = this.files.link(photoId);
```

- `link` does **not** check who is asking. That is the job of your module.
- For a list, `links(ids)` gives the links of many photos with one query. It does not check either.
- Listing photos (ATC-055): at most 3. Buyers get links only for a listing that is for sale.
- Crop photos (ATC-023): only the farmer sees them, so the website shows them with `StoredPhoto`. See
  [crop-photos.md](crop-photos.md).
- Product photos (ATC-078): at most 3, with `PRODUCT_PHOTO`. See [dealer-products.md](dealer-products.md).
- Send the link in your response. Never save or log it.
- `GET /api/shared/files/{id}` is only for the owner and administrators. A public page, such as the market, gets its
  links from its own module.
- A photo for a new kind of record needs a new `FilePurpose` and a migration for `files_purpose_check`.

## Where the photos are kept

| Where | Storage |
|---|---|
| Laptop and tests | A folder (`backend/target/files`). Nothing to set up. |
| Staging and production | A private Cloudflare R2 bucket, one for each. |

A server uses R2 when `FILES_R2_BUCKET` is set in its `.env`. On staging and production all four keys below are
**required**: `compose.staging.yaml` and `compose.prod.yaml` refuse to start without them, because photos saved inside
the container would be lost at the next deploy. On a laptop they stay empty, and the log says where photos go.

| Key | Value |
|---|---|
| `FILES_R2_BUCKET` | Name of the bucket |
| `FILES_R2_ENDPOINT` | `https://<account id>.r2.cloudflarestorage.com` |
| `FILES_R2_ACCESS_KEY_ID`, `FILES_R2_SECRET_ACCESS_KEY` | From an R2 API token with "Object Read & Write" for **this bucket only** |

In Cloudflare, keep public access (`r2.dev` and custom domains) **off** for these buckets.
