# SafePath UNIMAS — Member A (`feature/member-a-contacts`)

This branch contains **only Member A's implementation** (Trusted Contacts, Room local database, input validation, and shared navigation bar) so Member A can present and demonstrate their own code cleanly without other members' screens.

The full integrated 5-screen team app lives on the `main` branch.

## Member A Files

| File | Purpose |
|---|---|
| `app/src/main/java/com/apexapps/safepath/TrustedContactsActivity.kt` | Trusted Contacts screen: add, list, edit, delete contacts with validation & delete confirmation dialog |
| `app/src/main/java/com/apexapps/safepath/TrustedContactStore.kt` | Room `@Entity` (`TrustedContact`), `@Dao` (`TrustedContactDao` full CRUD), `AppDatabase` singleton, and `normalizeMalaysianMobile()` phone validation |
| `app/src/main/java/com/apexapps/safepath/SafePathActivity.kt` | Shared base Activity, light/dark palette, and bottom navigation bar controller |
| `app/src/main/res/layout/view_bottom_navigation.xml` | Shared four-tab bottom navigation bar layout |

## Demo & Test Checklist

- **Add standard number:** `Kak Ain` / `012-345 6789` → normalized to `0123456789`, toast `"Contact saved."`
- **Add `+60` / 11-digit number:** `+60 11-2345 6789` → normalized to `01123456789`
- **Empty nickname:** shows red border & `"Enter a nickname."`
- **Invalid phone (`0123` or letters):** shows red border & `"Enter a valid Malaysian mobile number."`
- **Edit contact:** tap Pencil icon → edit nickname/phone → tap `Save changes`
- **Delete confirmation:** tap Trash icon → `Cancel` keeps contact; `Delete` removes contact (`"Contact deleted."`)
- **Offline Room persistence:** restart app or enable Airplane Mode → contacts persist in local SQLite (`safepath.db`)
- **Dark mode:** toggle system Dark theme → adapts cleanly via `SafePathPalette`
