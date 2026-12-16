# Homivo customer account

The marketplace account menu and account navigation link to `/customer/profile`,
`/customer/addresses`, and `/customer/settings`. All endpoints below require an active customer
session and a bearer access token. The server derives the owner from the token. Address IDs
belonging to another customer return `404`.

All paths below are relative to `/api/v1/customer`.

| Method and path | Request | Success |
| --- | --- | --- |
| `GET /profile` | — | `200` with the signed-in customer's profile |
| `PATCH /profile` | `fullName`, `phoneNumber` | `200` with updated profile |
| `GET /profile/photo` | — | `200` with private PNG or `404` if absent |
| `PUT /profile/photo` | Multipart field `photo` | `200` with updated profile |
| `DELETE /profile/photo` | — | `200` with updated profile |
| `GET /addresses` | — | `200` with array of saved addresses, default first |
| `POST /addresses` | Address fields | `201` with created address |
| `PUT /addresses/{id}` | Address fields | `200` with updated address |
| `DELETE /addresses/{id}` | — | `204` |
| `PUT /addresses/{id}/default` | — | `200` with the new default address |
| `GET /locations/provinces` | — | `200` with `{code, name}[]` |
| `GET /locations/provinces/{provinceCode}/wards` | — | `200` with `{code, name}[]` |
| `PUT /settings/password` | `currentPassword`, `newPassword`, `confirmPassword` | `204` and an expired refresh cookie |

## Profile and password

Profile responses use the authentication user representation, including `id`, `fullName`,
`phoneNumber`, `email`, `createdAt` (UTC ISO 8601), `googleOnly`, and `avatarUrl` when an image
exists. The website also reads this information through `GET /api/v1/auth/me`. Email and
creation date are read-only. Phone numbers follow the existing Vietnamese mobile normalization
rules. Duplicates return `409 PHONE_NUMBER_ALREADY_EXISTS`.

The avatar URL is relative to the configured API base and requires a bearer token. The query
parameter identifies the current image revision for the frontend. The image always comes from the
authenticated account. Uploads accept JPG and PNG up to the configured per-file limit (5 MB by
default), with source dimensions between 100 and 12,000 px per side. The API samples large images
and stores a PNG without source metadata in the existing private file store. Old images are
removed after a successful replacement or deletion.

Password changes require the current password and enforce the existing BCrypt policy (8 characters
minimum and 72 UTF-8 bytes maximum). Password changes invalidate every previously issued customer
access and refresh token immediately. Send the browser request with credentials so it honors the
refresh cookie expiration. Google-only accounts manage their password through Google.

## Addresses and locations

```json
{
  "label": "HOME",
  "contactName": "Nguyễn Minh Anh",
  "contactPhone": "0901234567",
  "provinceCode": "01",
  "wardCode": "00004",
  "streetAddress": "10 Phan Đình Phùng",
  "notes": "Vào cổng bên hông"
}
```

Supported labels are `HOME` (Nhà riêng), `WORK` (Công ty), and `OTHER` (Khác). `notes` may be
omitted or null. The response also contains `id`, `provinceName`, `wardName`, and `isDefault`.
The first saved address becomes the default. When the default is deleted, the earliest remaining
address becomes the default. Address writes for a customer are serialized, and the database
enforces a unique default per customer. Future modules can resolve a saved address by both customer
ID and address ID and retain a snapshot if the address must remain unchanged after a request is placed.

Homivo bundles a two-level directory with 34 provinces/cities and 3,321 wards, communes and
special zones. Province and ward codes remain strings to retain leading zeros. The API validates
each province/ward pair and stores both official codes and display names. The directory is
adapted from the September 20, 2026 snapshot by Địa Chỉ Việt. Homivo selected and grouped the
province/ward names and codes into a TSV. [Source dataset](https://diachiviet.com/du-lieu-mo/),
[CC BY 4.0 license](https://creativecommons.org/licenses/by/4.0/),
[Government decision 19/2025/QĐ-TTg](https://vanban.chinhphu.vn/?classid=1&docid=214409&orggroupid=3&pageid=27160).

### Street suggestions

`GET /api/v1/customer/locations/provinces/{provinceCode}/wards/{wardCode}/streets` returns
the named streets in the selected ward as a JSON string array. Homivo filters locally as the
customer types and preserves any leading house number when applying a suggestion. Customers can
also enter an address manually. Search text stays in the browser.

The street directory contains 117,870 ward–street pairs for 3,151 wards. Data © OpenStreetMap
contributors, via the APIBox `vn-streets` snapshot published November 29, 2026. Homivo retained
ward codes and street names, normalized whitespace, and distributed them as a separate TSV.gz
database in `backend/src/main/resources/customer/vietnamese-streets-20261129.tsv.gz` under
ODbL 1.0. Individual contents are licensed under DbCL 1.0. Coverage depends on the named roads
recorded in OpenStreetMap. [Source snapshot](https://apibox.io.vn/data/vn-streets/20261129.json.gz),
[OpenStreetMap attribution](https://www.openstreetmap.org/copyright),
[ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/),
[DbCL 1.0](https://opendatacommons.org/licenses/dbcl/1-0/).
