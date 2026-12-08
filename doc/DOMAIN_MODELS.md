# 📐 Domain Models & Lifecycle Rules

This document specifies the core domain models, accounting constraints, entity lifecycles, and transaction mechanics of the **Lojinha** system.

All domain models reside in the shared Kotlin Multiplatform (KMP) module under `shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/`.

---

## 🏛️ Standard Architecture Rules

1. **UUID Primary & Foreign Keys:** All entities use UUID strings (v4) for primary and foreign key references.
2. **Integer Monetary Values (Cents in BRL):**
   * Monetary amounts are stored strictly as **`Long` representing integer cents** (e.g., `R$ 10,50` → `1050L`).
   * No floating-point math is used for financial calculations to eliminate IEEE-754 precision errors.
   * All internal accounting records remain strictly in **Brazilian Real (BRL)**.
3. **Discrete Quantities & Weights:**
   * Quantities are stored as **`Long`**: exact unit count for piece items (`PIECE`), and **integer grams** for weighted items (`WEIGHT`, e.g., `1,5 kg` → `1500L`).
   * Inputs accept both comma `,` and period `.` decimal separators (e.g., `1,5` and `1.5` both parse to `1500 g`).
   * Outputs are formatted with `,` and unit suffixes (e.g., `1,5 kg`).
4. **Scoped Barcode Scanning:**
   * **Main Screen (User Selection):** Listens strictly for user barcodes (`userBarcode` / `userBarcodeNumber`). Requires an `Enter` / carriage-return suffix to prevent premature substring matching.
   * **Shopping Screen:** Listens strictly for product barcodes (`Product.barcodes`).
5. **Secondary Reference Currency (Visual Helper):**
   * Users can select an optional secondary display currency (`USD` `US$` or `EUR` `€`) in their User Settings (default: `NONE`).
   * Wherever BRL amounts are rendered, the secondary currency conversion is computed using the admin-configured static exchange rate and displayed in muted text (e.g., `R$ 15,50` `(≈ US$ 2,79)`).
6. **Accent & Case Insensitive Collation:**
   * User search, product filtering, and sorting ignore accents and case (e.g., searching `joao` matches `João`).

---

## 👤 1. User

Defined in [`User.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/User.kt).

### Fields
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `name` | `String` | Unique user name displayed in kiosk and admin views. |
| `nickname` | `String?` | Optional unique short nickname (max `MAX_USER_NICKNAME_LENGTH = 10` chars), used by `veggieDisplayName` in Veggie Worker PDFs and sorting matrices. |
| `balance` | `Long` | Current account balance in cents. Can be negative (no hard credit limit enforced). |
| `language` | `Language` | Preferred UI language (`BR`, `EN`, `DE`). Default: `BR`. |
| `secondaryCurrency` | `SecondaryCurrency` | Visual reference currency (`NONE`, `USD`, `EUR`). Default: `NONE`. |
| `pin` | `String?` | Optional numeric PIN, hashed using SHA-256 with salt. |
| `requirePinOnKiosk` | `Boolean` | Whether the PIN prompt is enforced when logging in on the Desktop POS kiosk. Default: `true`. |
| `barcodeBypassPin` | `Boolean` | Whether scanning the user's personal barcode on the Desktop POS kiosk bypasses the PIN prompt. Default: `false`. |
| `userBarcode` | `String?` | Optional scanned barcode string (e.g., Code 128 / EAN). |
| `userBarcodeNumber` | `String?` | Optional visual barcode identifier displayed on badges/cards. |
| `isActive` | `Boolean` | Whether the user is active on the POS terminal. Default: `true`. |
| `isDeleted` | `Boolean` | Soft-delete flag. Default: `false`. |
| `separateBuyerPdfPacking` | `Boolean` | Whether this user's veggie orders are grouped into a separate packing section on the Supplier Shopping List PDF. Default: `false`. |
| `avatar` | `UserAvatarConfig` | Visual avatar configuration (`type`: `INITIALS` or `EMOJI`, `emoji`: String, `colorHex`: String). |

### Lifecycle Rules
* **Barcode Pair Constraint:** `userBarcode` and `userBarcodeNumber` must either **both be present** or **both be null**.
* **Deactivation (`isActive = false`):**
  * Hides the user from the POS Main Screen terminal.
  * Preserves full transaction history and ledger integrity.
  * Deactivated users can be reactivated at any time in the Admin panel.
* **Soft Delete (`isDeleted = true`):**
  * Moves the user to the "Deleted Accounts" section in the Admin panel.
  * Excludes user from active and deactivated counts and bulk billing lists.
  * Soft-deleted users can be restored at any time in the Admin panel.
* **Hard Delete (Permanent Removal):**
  * Allowed **only** if the user has **zero** historical transactions.
  * If transactions exist, hard delete is blocked and soft delete is enforced to preserve the immutable audit ledger.
* **Balance Warning Levels (`balanceWarningLevel`):**
  * Dynamically computes the user's warning status based on configurable thresholds in `SystemSettings`:
    $$\text{level} = \begin{cases} \text{NEGATIVE} & \text{if } \text{balance} < \text{redThresholdCents} \\ \text{LOW\_BALANCE} & \text{if } \text{balance} \le \text{yellowThresholdCents} \\ \text{NORMAL} & \text{otherwise} \end{cases}$$
  * Default baseline thresholds: **Yellow** = R$ 300,00 (`30000L`), **Red** = R$ 0,00 (`0L`).
  * Triggers visual amber or red warning banners in the kiosk shopping view, user history view, and admin tables.

---

## 📦 2. Product

Defined in [`Product.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/Product.kt).

### Fields
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `name` | `String` | Product title displayed in catalog and cart. |
| `barcodes` | `List<Barcode>` | List of associated barcodes (`code`: String, `description`: String?, e.g., "Single Can", "6-Pack"). |
| `basePrice` | `Long` | Base price in cents (without markup). |
| `unitType` | `UnitType` | `PIECE` (sold per unit) or `WEIGHT` (sold by weight, priced per kilogram). |
| `stockQuantity` | `Long` | Current inventory count (exact units for `PIECE`, grams for `WEIGHT`). |
| `customMarkupPercent` | `Double?` | Optional product-specific markup percentage overriding global markup. |
| `isActive` | `Boolean` | Catalog visibility status. Default: `true`. |

### Pricing & Lifecycle Rules
* **Effective Unit Price Calculation:**
  $$\text{effectivePrice} = \text{round}\left(\text{basePrice} \times \left(1 + \frac{\text{markupPercent}}{100}\right)\right)$$
  Where $\text{markupPercent}$ is `customMarkupPercent` if set, otherwise `globalMarkupPercent`.
* **Catalog Deactivation:** Deactivating a product (`isActive = false`) hides it from the shopping catalog while retaining historical consistency.
* **Catalog Deletion:** Permanently deleting a product removes it from the catalog, but **never alters or corrupts past transactions**, because past transactions snapshot product names, unit types, and prices.

---

## 📜 3. Transaction (Append-Only Ledger)

Defined in [`Transaction.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/Transaction.kt).

Transactions represent an **immutable, append-only ledger**. Historical records are never modified or deleted. Reversals and corrections create new linked transaction entries.

### Fields
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `userId` | `String` (UUID) | Foreign reference to the associated user. |
| `userNameSnapshot` | `String` | Snapshot of the user's name at the time of the transaction. |
| `timestamp` | `Long` | Epoch milliseconds when the transaction occurred. |
| `type` | `TransactionType` | `PURCHASE`, `ADMIN_DEPOSIT`, `ADMIN_WITHDRAWAL`, `CANCELLATION`, `CORRECTION`, `VEGGIE`. |
| `referenceTransactionId` | `String?` | References the original transaction ID for cancellations and corrections. |
| `note` | `String?` | Human-readable note or structured system note identifier. |
| `totalAmount` | `Long` | Amount in cents (negative for purchases/debits, positive for deposits/refunds). |
| `items` | `List<TransactionItem>` | Itemized line items for purchases, cancellations, and corrections. |
| `userBalanceBefore` | `Long?` | User account balance immediately before this transaction. |
| `userBalanceAfter` | `Long?` | User account balance immediately after this transaction. |

### Transaction Item (`TransactionItem`)
| Field | Type | Description |
|---|---|---|
| `productId` | `String` (UUID) | UUID of the purchased product (retained without foreign key cascade delete). |
| `productName` | `String` | Snapshot of the product name at purchase time. |
| `unitType` | `UnitType` | Snapshot of `PIECE` or `WEIGHT`. |
| `quantity` | `Long` | Units count for `PIECE`, weight in grams for `WEIGHT`. |
| `unitPriceAtPurchase` | `Long` | Price per unit in cents **including** markup snapshot. |
| `previousQuantity` | `Long?` | Quantity prior to correction (used for auditing purchase revisions). |

### Line Total Calculation
$$\text{lineTotal} = \begin{cases} \text{unitPriceAtPurchase} \times \text{quantity} & \text{if } \text{unitType} = \text{PIECE} \\ \text{round}\left(\frac{\text{unitPriceAtPurchase} \times \text{quantity}}{1000}\right) & \text{if } \text{unitType} = \text{WEIGHT} \end{cases}$$

### Reversal & Correction Mechanics
1. **Full Purchase Cancellation (`CANCELLATION`):**
   * Creates a new `CANCELLATION` transaction referencing `referenceTransactionId`.
   * Restores inventory for all items in the original purchase (if the products still exist in the catalog).
   * Fully credits the original purchase amount back to the user's balance.
2. **Purchase Correction (`CORRECTION`):**
   * Used when a customer or admin needs to correct item quantities post-purchase (e.g., 3 cans were scanned instead of 2).
   * Computes differential quantities: $\Delta \text{qty} = \text{newQuantity} - \text{originalQuantity}$.
   * Creates a new `CORRECTION` transaction with the line items showing previous and new quantities.
   * Adjusts inventory by $-\Delta \text{qty}$ and adjusts user balance by $-\Delta \text{amount}$.
3. **Non-Purchase Storno (`ADMIN_DEPOSIT` / `ADMIN_WITHDRAWAL`):**
   * Reverses accidental manual balance adjustments.
   * Creates an opposing transaction linked via `referenceTransactionId` and system note.

---

## 📋 4. Billing List (Bulk Billing)

Defined in [`BillingList.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/BillingList.kt).

Manages community recurring charges (e.g., monthly gym/locker dues, shared expenses).

### Fields
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `name` | `String` | List title (e.g., "Monthly Locker Fee"). |
| `type` | `BillingListType` | `FIXED` (uniform base price per unit) or `VARIABLE` (individual user amounts). |
| `basePrice` | `Long?` | Unit price in cents for `FIXED` lists. |
| `comment` | `String?` | Optional admin description or notes. |
| `isDeleted` | `Boolean` | Soft-delete flag. |
| `users` | `List<BillingListUser>` | Assigned users and their multiplier quantities. |
| `lastExecutionTime` | `Long?` | Epoch milliseconds when this list was last batch-executed. |

### Batch Execution Rules
* When executing a billing list, the system generates an atomic batch of individual debit transactions for all assigned active users.
* Deducts each member's balance and records `lastExecutionTime`.
* If a member was soft-deleted or deactivated prior to execution, they are excluded from the batch run.

---

## ⚙️ 5. System Settings

Defined in [`SystemSettings.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/SystemSettings.kt).

Single-row configuration entity persisted in Room SQLite.

### Fields
| Field | Type | Default | Description |
|---|---|---|---|
| `adminPasswordHash` | `String` | SHA-256 of `"admin"` | Master admin password hash. |
| `buyerPasswordHash` | `String` | `""` | Optional Supplier Portal password hash (enables the scoped Supplier Portal role when non-blank). |
| `buyerLoginName` | `String` | `"Supplier"` | Dynamic login identifier for the Supplier Portal (case/accent-insensitive, reserved alongside `"Admin"` against all user names and nicknames). |
| `diningHallPasswordHash` | `String` | `""` | Optional Dining Hall Portal password hash (enables the scoped Dining Hall Portal role when non-blank). |
| `diningHallLoginName` | `String` | `"DiningHall"` | Dynamic login identifier for the Dining Hall Portal (case/accent-insensitive, reserved alongside `"Admin"` against all user names and nicknames). |
| `globalMarkupPercent` | `Double` | `0.0` | Default markup percentage applied to catalog items without custom markup. |
| `usdExchangeRate` | `Double` | `0.18` | Conversion rate: 1 BRL = X USD (manual or via API). |
| `eurExchangeRate` | `Double` | `0.16` | Conversion rate: 1 BRL = X EUR (manual or via API). |
| `autoUpdateExchangeRates` | `Boolean` | `true` | Automatically fetch latest exchange rates on application startup. |
| `lastExchangeRateUpdateTimestamp` | `Long?` | `null` | Unix epoch milliseconds of when rates were last refreshed via API. |
| `yellowBalanceWarningThresholdCents` | `Long` | `30000L` | Balance threshold in cents for displaying yellow low-balance warning banner (R$ 300,00). |
| `redBalanceWarningThresholdCents` | `Long` | `0L` | Balance threshold in cents for displaying red negative-balance warning banner (R$ 0,00). |
| `inactivityTimeoutMinutes` | `Int` | `3` | Kiosk idle timeout before auto-logout (min: 2 min). |
| `supportEmail` | `String?` | `null` | Administrator/developer email for crash reports and diagnostics. |
| `oneDriveClientId` | `String` | `"202e1c94-..."` | Microsoft Entra Application (Client) ID. |
| `oneDriveRefreshToken` | `String?` | `null` | Persisted OAuth2 refresh token for cloud uploads. |
| `oneDriveAccountEmail` | `String?` | `null` | Display email of connected Microsoft account. |
| `oneDriveAccountName` | `String?` | `null` | Display name of connected Microsoft account. |
| `oneDriveDefaultFolder` | `String` | `"/LojinhaBackups"` | Target folder in user's OneDrive. |
| `oneDriveTenant` | `String` | `"common"` | Microsoft Entra tenant identifier for OAuth2 PKCE. |
| `veggieAutoOpenEnabled` | `Boolean` | `false` | Enables automatic weekly Veggie Order round opening. |
| `veggieAutoOpenDayOfWeek` | `Int` | `1` | ISO day of week (`1` = Monday .. `7` = Sunday) for auto-opening rounds. |
| `veggieAutoOpenTime` | `String` | `"08:00"` | Local 24-hour `"HH:mm"` time slot for auto-opening rounds. |
| `defaultVeggieBuyerFeeCents` | `Long` | `0L` | Default supplier operation fee (in cents) pre-filled on new rounds. |
| `defaultVeggieTransportFeeCents` | `Long` | `0L` | Default transport fee (in cents) pre-filled on new rounds. |

---

## 🔄 6. Backup Routine

Defined in [`BackupRoutine.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/BackupRoutine.kt).

Configures automated and manual backup jobs.

### Fields
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `name` | `String` | Routine title (e.g., "Daily Nightly Backup"). |
| `isEnabled` | `Boolean` | Whether the routine is active in the scheduler. |
| `type` | `BackupType` | `LOCAL` (local disk directory) or `ONEDRIVE` (cloud). |
| `fileType` | `BackupFileType` | `DB` (SQLite file), `CSV` (table exports), or `BOTH`. |
| `writeMode` | `BackupWriteMode` | `CREATE_NEW_FILE` (timestamped versions) or `OVERWRITE_LATEST`. |
| `scheduleConfig` | `BackupScheduleConfig` | Schedule trigger strategy (see below). |
| `backupLocationPath` | `String` | Local directory path or OneDrive folder path. |
| `lastBackupTimestamp` | `Long?` | Epoch milliseconds when routine was last executed. |

### Schedule Trigger Strategies (`BackupScheduleConfig`)
1. **`Timed(timeOfDay = "HH:mm")`:** Fires once daily at the specified 24-hour time.
2. **`Interval(intervalHours, intervalMinutes)`:** Fires periodically at the specified elapsed interval.
3. **`OnDataChange(debounceMs = 1000)`:** Listens to database mutation events and fires automatically after a short debounce window.

---

## 📝 7. Admin Note & Customer Suggestion

Defined in [`AdminNote.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/AdminNote.kt).

Stores customer wishlist requests, restock suggestions, or system-generated stock alerts submitted from the kiosk shopping screen, purchase workflows, or admin dashboard.

### Fields
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `message` | `String` | Note, suggestion message (maximum 1000 characters), or structured system note code (`SYSNOTE\|...`). |
| `userId` | `String` (UUID or `"SYSTEM"`) | ID of the user submitting the note, or `AdminNote.SYSTEM_USER_ID` (`"SYSTEM"`) for automated alerts. |
| `userNameSnapshot` | `String` | Snapshot of the user name at submission time (or `"System"`). |
| `timestamp` | `Long` | Epoch milliseconds when the note was created. |

### Rules & Integration
* Users can submit suggestions via the lightbulb button in the Shopping Screen header without requiring admin privileges.
* **Stock-Zero System Alerts (`isSystem`):** When a `PURCHASE` transaction atomically depletes a product's stock from `> 0` to `0`, [`TransactionDao`](../shared/src/jvmMain/kotlin/de/joelneumann/lojinha/data/dao/TransactionDao.kt) inserts a system note formatted as `SYSNOTE|STOCK_ZERO|<productName>|<customerName>`, decoded dynamically into the active admin UI language via `SystemNoteHelper`.
* All notes are persisted in the `admin_notes` table in SQLite Room and exported during CSV backups as `admin_notes.csv`.
* The Admin Notes tab (`F1`) provides search (including decoded system alerts), 1-click handoff of stock-zero alerts to the Shopping List, and deletion with instant reactive UI updates and LAN Server-Sent Events sync.

---

## 🛒 8. Shopping List Item

Defined in [`ShoppingListItem.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/ShoppingListItem.kt).

Maintains a persistent, ordered restocking list in the `shopping_list_items` table with weekly export review tracking.

### Fields
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `productId` | `String?` (UUID) | Optional reference to an existing catalog `Product` (`null` for custom non-catalog items). |
| `name` | `String` | Display item or product name. |
| `quantity` | `String` | Required restock quantity (arbitrary freeform text for all entries, e.g., `10 pcs`, `2,5 kg`, or `2 boxes`). |
| `source` | `ShoppingListSource` | Origin of the entry: `LOJINHA` (store restock) or `DINING_HALL` (submitted via the Dining Hall Portal). |
| `category` | `String?` | Optional section/category name (used for grouping Dining Hall items). |
| `sortOrder` | `Int` | Persistent manual display order (updated via drag-and-drop). |
| `createdAt` | `Long` | Epoch milliseconds when the entry was created. |
| `lastExportedName` | `String?` | Item name captured during the previous PDF export (`null` for newly added items). |
| `lastExportedQuantity` | `String?` | Item quantity captured during the previous PDF export (`null` for newly added items). |
| `isConfirmedForCurrentExport` | `Boolean` | Whether an existing item has been explicitly confirmed or edited since the last PDF export. |

### Weekly Review & Export Lifecycle Rules
* **Computed Review States:**
  * `isNewlyAdded` (`lastExportedQuantity == null`): Item was added after the last PDF export (**New**).
  * `isContentChanged` (`lastExportedQuantity != null && (name != lastExportedName || quantity != lastExportedQuantity)`): Item name or quantity differs from the previous export (**Edited**).
  * `isReviewedForExport` (`isNewlyAdded || isConfirmedForCurrentExport`): Item is ready for the next export.
  * `isPendingReview` (`!isReviewedForExport`): Item was carried over from a prior export and has not yet been edited or confirmed (**Unadjusted**).
* **Export Baseline Commit (`commitExportBaseline`):** Whenever the Shopping List PDF is exported (via Desktop or `/api/admin/shopping-list/pdf`), `lastExportedName` and `lastExportedQuantity` are updated to the current `name` and `quantity`, and `isConfirmedForCurrentExport` is reset to `false` so all remaining items begin the next cycle as `Unadjusted`.
* **Conflict-Free Updates:** Adding a product or custom item that already exists on the list pre-fills and updates the existing row in place rather than creating duplicates.

---

## 📊 9. Product Stock Adjustment & History

Defined in [`ProductHistoryEntry.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/ProductHistoryEntry.kt).

Tracks manual inventory changes and initial stock baselines in the `product_stock_adjustments` table, combined with `PURCHASE` and `CANCELLATION` transactions into a unified paginated timeline (`ProductHistoryEntry`).

### `ProductStockAdjustment` Fields
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `productId` | `String` (UUID) | Foreign reference to the associated product. |
| `timestamp` | `Long` | Epoch milliseconds when the adjustment occurred. |
| `deltaQuantity` | `Long` | Signed stock change (units for `PIECE`, grams for `WEIGHT`). |
| `resultingQuantity` | `Long?` | Optional recorded stock level immediately after the adjustment. |
| `note` | `String?` | System note key or human-readable adjustment description (e.g., initial stock vs. manual restock). |

### Rules & Integration
* Creating a product or adjusting its stock records a corresponding `ProductStockAdjustment` entry.
* When upgrading existing databases to Room v17+, migration seeding establishes an initial stock baseline so historical timelines remain consistent.
* The Product History modal aggregates `STOCK_ADJUSTMENT`, `PURCHASE`, and `CANCELLATION` events in chronological pages (`25`, `50`, or `100` entries per page) with a computed `stockAfter` column.

---

## 🥬 10. Veggie Orders

Defined in [`VeggieModels.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/VeggieModels.kt).

Manages recurring weekly produce ordering rounds, dual-unit catalogs, and proportional market settlement:

* **`VeggieUnitType`:** Defines ordering and delivery units (`id`, `name`, `allowDecimals`, `isActive`).
* **`VeggieProduct`:** Catalog item (`id`, `name`, `description`, `estimatedPriceCents`, `unitTypeId`, optional `deliveryUnitTypeId`, `imageFileName`, `excludeFromBuyerPdf`, `separateBuyerPdfPacking`, `isActive`, `isDeleted`).
* **`VeggieOrderRound`:** Weekly round (`OPEN`, `CLOSED`, `SETTLED`) with `buyerOperationFeeCents`, `transportFeeCents`, optional `transporterUserId`, PDF export timestamps (`buyerPdfExportedAt`, `workerPdfExportedAt`, `buyerPortalPdfExportedAt`), and `ordersUpdatedAt` (tracks whether orders changed after the last Supplier Portal PDF export).
* **`VeggieRoundProductSettlement`:** Per-product market settlement record (`marketUnitPriceCents`, `totalSpentCents`).
* **`VeggieOrderEntry`:** Per-user, per-product order line with snapshotted product/unit names, `orderedQuantityScaled`, `actualQuantityScaled`, `effectiveUnitPriceCents`, and `finalItemTotalCents`. Quantities use fixed-point scaling (`VEGGIE_QTY_SCALE = 1000L`, e.g., `1,5` → `1500L`).

👉 **For round lifecycle rules, auto-open scheduling, Largest Remainder settlement math, and Customer Portal integration, see [Veggie Orders & Customer Network Portal](VEGGIE_ORDERS.md).**

---

## 🍽️ 11. Dining Hall Master List & Categories

Defined in [`DiningHallCategory.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/DiningHallCategory.kt) and [`DiningHallMasterItem.kt`](../shared/src/commonMain/kotlin/de/joelneumann/lojinha/domain/model/DiningHallMasterItem.kt).

Supports the password-protected **Dining Hall Portal** (`diningHallLoginName` / `diningHallPasswordHash` in `SystemSettings`), allowing dining hall staff to maintain reusable categorized items and push requests onto the shared `shopping_list_items` table with `source = ShoppingListSource.DINING_HALL`.

### `DiningHallCategory` Fields (`dining_hall_categories`)
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `name` | `String` | Category/section display name (e.g., `Limpeza`, `Alimentos`). |
| `sortOrder` | `Int` | Persistent section ordering. |
| `createdAt` | `Long` | Epoch milliseconds when created. |

### `DiningHallMasterItem` Fields (`dining_hall_master_items`)
| Field | Type | Description |
|---|---|---|
| `id` | `String` (UUID) | Unique primary key. |
| `name` | `String` | Reusable item name. |
| `category` | `String?` | Optional category/section name (`null` if uncategorized). |
| `sortOrder` | `Int` | Persistent display order. |
| `createdAt` | `Long` | Epoch milliseconds when created. |
