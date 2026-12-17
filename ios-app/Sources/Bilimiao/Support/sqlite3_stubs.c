/*
 * 为 androidx.sqlite:sqlite-bundled 精简版 sqlite3.o 未编译的扩展/废弃/Win32 API 提供占位符号，
 * 避免 ld64.lld 在未剥离 cinterop wrapper 时报 undefined symbol 或运行时 dyld 找不到符号。
 * 这些接口在 iOS 端不会被调用。
 */

int sqlite3_aggregate_count(void *ctx) { (void)ctx; return 0; }
int sqlite3_enable_shared_cache(int enable) { (void)enable; return 0; }
int sqlite3_expired(void *stmt) { (void)stmt; return 0; }
int sqlite3_global_recover(void) { return 0; }
int sqlite3_memory_alarm(void *cb, void *arg, long long threshold) { (void)cb; (void)arg; (void)threshold; return 0; }
int sqlite3_mutex_held(void *m) { (void)m; return 0; }
int sqlite3_mutex_notheld(void *m) { (void)m; return 0; }
void *sqlite3_profile(void *db, void *xProfile, void *pArg) { (void)db; (void)xProfile; (void)pArg; return 0; }
void sqlite3_progress_handler(void *db, int nOps, void *xProgress, void *pArg) { (void)db; (void)nOps; (void)xProgress; (void)pArg; }
int sqlite3_snapshot_cmp(void *p1, void *p2) { (void)p1; (void)p2; return 0; }
void sqlite3_snapshot_free(void *p) { (void)p; }
int sqlite3_snapshot_get(void *db, const char *zSchema, void **ppSnapshot) { (void)db; (void)zSchema; (void)ppSnapshot; return 1; }
int sqlite3_snapshot_open(void *db, const char *zSchema, void *pSnapshot) { (void)db; (void)zSchema; (void)pSnapshot; return 1; }
int sqlite3_snapshot_recover(void *db, const char *zDb) { (void)db; (void)zDb; return 1; }
int sqlite3_stmt_scanstatus(void *pStmt, int idx, int iScanStatusOp, void *pOut) { (void)pStmt; (void)idx; (void)iScanStatusOp; (void)pOut; return 1; }
void sqlite3_stmt_scanstatus_reset(void *pStmt) { (void)pStmt; }
int sqlite3_stmt_scanstatus_v2(void *pStmt, int idx, int iScanStatusOp, int flags, void *pOut) { (void)pStmt; (void)idx; (void)iScanStatusOp; (void)flags; (void)pOut; return 1; }
void sqlite3_thread_cleanup(void) {}
void *sqlite3_trace(void *db, void *xTrace, void *pArg) { (void)db; (void)xTrace; (void)pArg; return 0; }
int sqlite3_transfer_bindings(void *pFromStmt, void *pToStmt) { (void)pFromStmt; (void)pToStmt; return 0; }
int sqlite3_unlock_notify(void *db, void *xNotify, void *pArg) { (void)db; (void)xNotify; (void)pArg; return 1; }
int sqlite3_win32_set_directory(unsigned long type, void *zValue) { (void)type; (void)zValue; return 1; }
int sqlite3_win32_set_directory8(unsigned long type, const char *zValue) { (void)type; (void)zValue; return 1; }
int sqlite3_win32_set_directory16(unsigned long type, const char *zValue) { (void)type; (void)zValue; return 1; }
