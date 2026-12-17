package com.tangoplus.tangoface.data.api

import android.content.Context
import android.util.Log
import com.tangoplus.tangoface.ui.measure.vm.ScanUserInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * 3D 얼굴 스캔 진행 중/미수령 세션을 SharedPreferences에 영구 저장.
 * 앱이 예기치 않게 종료되거나 화면을 이탈했다가 다시 실험실(ModelScanFragment)로 돌아와도
 * sessionId + sessionSecret을 통해 서버에서 상태 조회 및 GLB 결과 수신이 가능하도록 보장합니다.
 */
object PendingScanStore {
    private const val TAG = "PendingScanStore"
    private const val PREF_NAME = "tangoface_pending_3d_scans"
    private const val KEY_SESSIONS = "sessions_json"
    private const val MAX_AGE_MS = 24L * 60L * 60L * 1000L // 24시간 지난 미완료 항목 자동 정리

    data class PersistedScanJob(
        val item: ScanHistoryItem,
        val userInfo: ScanUserInfo? = null
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun loadAll(context: Context): List<PersistedScanJob> {
        val raw = prefs(context).getString(KEY_SESSIONS, null) ?: return emptyList()
        val now = System.currentTimeMillis()
        val result = mutableListOf<PersistedScanJob>()
        var pruned = false

        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val sessionId = obj.optString("sessionId", "")
                val sessionSecret = obj.optString("sessionSecret", "")
                if (sessionId.isBlank() || sessionSecret.isBlank()) continue

                val createdAt = obj.optLong("createdAt", now)
                if (now - createdAt > MAX_AGE_MS) {
                    pruned = true
                    continue
                }

                val savedSn = if (obj.has("savedTempServerSn") && !obj.isNull("savedTempServerSn")) {
                    obj.optInt("savedTempServerSn")
                } else {
                    null
                }
                if (savedSn != null) {
                    pruned = true
                    continue
                }

                val item = ScanHistoryItem(
                    sessionId = sessionId,
                    sessionSecret = sessionSecret,
                    pairingCode = obj.optString("pairingCode", ""),
                    createdAt = createdAt,
                    status = obj.optString("status", "UPLOADED"),
                    progressPercent = obj.optInt("progressPercent", 0),
                    remainingSeconds = obj.optInt("remainingSeconds", 0),
                    stageMessage = obj.optString("stageMessage", ""),
                    glbDownloadUrl = obj.optString("glbDownloadUrl", "").ifBlank { null },
                    localGlbPath = obj.optString("localGlbPath", "").ifBlank { null },
                    savedTempServerSn = null,
                    failReason = obj.optString("failReason", "").ifBlank { null }
                )

                val userObj = obj.optJSONObject("userInfo")
                val userInfo = userObj?.let {
                    ScanUserInfo(
                        name = it.optString("name", "GUEST"),
                        mobile = it.optString("mobile", ""),
                        birthday = it.optString("birthday", ""),
                        gender = it.optInt("gender", -1),
                        nationality = it.optString("nationality", ""),
                        uuid = it.optString("uuid", "")
                    )
                }

                result.add(PersistedScanJob(item = item, userInfo = userInfo))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse pending scans: ${e.message}")
        }

        if (pruned) {
            saveList(context, result)
        }
        return result.sortedByDescending { it.item.createdAt }
    }

    @Synchronized
    fun upsert(context: Context, item: ScanHistoryItem, userInfo: ScanUserInfo? = null) {
        // 아직 연결/업로드되지 않은 빈 CREATED 세션이나 이미 DB 저장 완료된 세션은 저장 대상에서 제외
        val upper = item.status.uppercase()
        if (upper in listOf("IDLE", "READY_TO_SCAN", "CREATING", "CREATED")) {
            return
        }
        if (item.savedTempServerSn != null) {
            remove(context, item.sessionId)
            return
        }

        val current = loadAll(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.item.sessionId == item.sessionId }
        val mergedUserInfo = userInfo ?: current.getOrNull(existingIdx)?.userInfo
        val newEntry = PersistedScanJob(item = item, userInfo = mergedUserInfo)

        if (existingIdx >= 0) {
            current[existingIdx] = newEntry
        } else {
            current.add(0, newEntry)
        }
        saveList(context, current)
    }

    @Synchronized
    fun remove(context: Context, sessionId: String) {
        val current = loadAll(context)
        val filtered = current.filter { it.item.sessionId != sessionId }
        if (filtered.size != current.size) {
            saveList(context, filtered)
        }
    }

    private fun saveList(context: Context, list: List<PersistedScanJob>) {
        val arr = JSONArray()
        list.forEach { entry ->
            val item = entry.item
            val obj = JSONObject().apply {
                put("sessionId", item.sessionId)
                put("sessionSecret", item.sessionSecret)
                put("pairingCode", item.pairingCode)
                put("createdAt", item.createdAt)
                put("status", item.status)
                put("progressPercent", item.progressPercent)
                put("remainingSeconds", item.remainingSeconds)
                put("stageMessage", item.stageMessage)
                put("glbDownloadUrl", item.glbDownloadUrl ?: JSONObject.NULL)
                put("localGlbPath", item.localGlbPath ?: JSONObject.NULL)
                put("savedTempServerSn", item.savedTempServerSn ?: JSONObject.NULL)
                put("failReason", item.failReason ?: JSONObject.NULL)
                if (entry.userInfo != null) {
                    put("userInfo", JSONObject().apply {
                        put("name", entry.userInfo.name)
                        put("mobile", entry.userInfo.mobile)
                        put("birthday", entry.userInfo.birthday)
                        put("gender", entry.userInfo.gender)
                        put("nationality", entry.userInfo.nationality)
                        put("uuid", entry.userInfo.uuid)
                    })
                }
            }
            arr.put(obj)
        }
        prefs(context).edit().putString(KEY_SESSIONS, arr.toString()).apply()
    }
}
