package com.smartsavings.app.sync

/** Configuration for Google Sheets integration. */
object SheetsSync {
    /** OAuth scope required to read/write a user's spreadsheets. */
    const val SHEETS_SCOPE = "https://www.googleapis.com/auth/spreadsheets"

    /** Default spreadsheet provided by the user. */
    const val DEFAULT_SPREADSHEET_ID = "1OglL_sDlXqycAuysAMOV3Rtpp4IJR49LDdO4fOjgmi8"

    /** First sheet (gid=0) name; falls back to Sheet1. */
    const val DEFAULT_SHEET_NAME = "Sheet1"
}
