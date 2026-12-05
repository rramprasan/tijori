# Section 3 — File Storage (Import, Camera, Viewer)

**Goal:** Get files into the app safely, store them privately, show thumbnails, and view them inside the app.

**Depends on:** Section 2.

## Tasks
- [x] `FileStore` (in `core/files`):
  - `suspend fun importFromUri(documentId, uri): Attachment` — copy via `ContentResolver` into `filesDir/vault/<documentId>/<uuid>.<ext>`, read display name + size + MIME type.
  - `fun resolve(attachment): File`, `suspend fun delete(attachment)`, `suspend fun deleteAllFor(documentId)`.
  - Run on `Dispatchers.IO`. Reject files above a size limit (e.g. 50 MB) with a clear error.
- [x] Import from file picker: `ActivityResultContracts.OpenMultipleDocuments()` with MIME types `application/pdf`, `image/*`.
- [x] Capture from camera: `ActivityResultContracts.TakePicture()` into a `FileProvider` temp URI, then import (simplest, no CameraX needed). Multi-page: let the user take several photos in a row.
- [x] Optional: combine captured images into one PDF using `android.graphics.pdf.PdfDocument`.
- [x] "Share into DocVault": intent filter for `ACTION_SEND` / `ACTION_SEND_MULTIPLE` with PDFs and images → opens Add Document with files pre-attached.
- [x] Thumbnails: images via Coil; PDFs render page 1 with `PdfRenderer` into `cacheDir/thumbs/`.
- [x] In-app viewer screen: images with pinch-zoom; PDFs page-by-page with `PdfRenderer` in a `LazyColumn`.
- [x] "Open with / Share" action: `FileProvider` URI + `FLAG_GRANT_READ_URI_PERMISSION`.
- [x] `FileProvider` config in `res/xml/file_paths.xml` limited to `vault/` and the camera temp folder.
- [x] Hook `FileStore.deleteAllFor` into document deletion (TODO from section 2).

## Key files
- `core/files/FileStore.kt`, `MimeTypes.kt`, `ThumbnailGenerator.kt`
- `feature/documents/ui/viewer/ViewerScreen.kt`, `ViewerViewModel.kt`
- `res/xml/file_paths.xml`, manifest `<provider>` and share intent filter

## Done when
- Picking a PDF and an image creates attachment rows and files under `vault/`.
- Taking a photo works and the photo is stored.
- Thumbnails show for both images and PDFs.
- The viewer opens both types; multi-page PDFs scroll.
- Deleting a document removes its folder from `vault/`.
- Sharing a PDF from another app into DocVault works.

> **Status (2026-12-03):** all tasks done. Until section 4 exists, everything is exercised from the
> debug-only **Files lab** (Home → debug panel → "Open files lab"). Shared files currently land in the
> lab's pending list; section 4 must open Add Document with them pre-attached (`TODO(section-4)` in
> `DocVaultNavHost`).
>
> **Update (section 4):** the Files lab is gone; Add/Edit Document and Detail use these APIs, and
> shared files open Add Document with the files attached.

## Out of scope
Encryption (section 6), OCR.
