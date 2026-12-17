package com.eveningoutpost.dexdrip.glucomate.viewmodel
import android.app.Application
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eveningoutpost.dexdrip.glucomate.data.FoodStore
import com.eveningoutpost.dexdrip.glucomate.data.XdripSource
import com.eveningoutpost.dexdrip.glucomate.data.api.OpenFoodFactsApi
import com.eveningoutpost.dexdrip.glucomate.data.api.toFoodResult
import com.eveningoutpost.dexdrip.glucomate.data.api.rankForQuery
import com.eveningoutpost.dexdrip.glucomate.data.model.*
import com.eveningoutpost.dexdrip.glucomate.domain.DoseCalculator
import com.eveningoutpost.dexdrip.glucomate.domain.IOBCalculator
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Fork: GlucoMate's view model, running inside xDrip.
 *
 * The screens see the same fields and actions as in the standalone app. What changed is where
 * the data lives: readings and treatments are read from xDrip's database (see [XdripSource])
 * and refreshed every [REFRESH_MS], doses and carbs are saved as xDrip treatments, and saved
 * foods are kept by [FoodStore]. The dose maths ([DoseCalculator], [IOBCalculator],
 * SafetyEngine) is GlucoMate's, unchanged.
 *
 * One fix over the standalone app: insulin on board and the dose suggestion are recalculated on
 * every refresh, not only when a reading or dose arrives. Both depend on the current time (IOB
 * decays, and readings older than 15 minutes must block dosing), so without a tick they could
 * show values from when the screen last changed.
 */
class GlucoMateViewModel(app: Application) : AndroidViewModel(app) {
    private val api = OpenFoodFactsApi.create()
    private val prefs: SharedPreferences = com.eveningoutpost.dexdrip.glucomate.data.SettingsStore.prefs(app)
    private val _settings = MutableStateFlow(com.eveningoutpost.dexdrip.glucomate.data.SettingsStore.load(prefs))
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()
    fun updateSettings(transform: (UserSettings) -> UserSettings) { _settings.update(transform); com.eveningoutpost.dexdrip.glucomate.data.SettingsStore.save(prefs, _settings.value) }

    // ===== Data from xDrip ======================================================================
    private val _now = MutableStateFlow(System.currentTimeMillis())
    private val _latestReading = MutableStateFlow<GlucoseReading?>(null); val latestReading: StateFlow<GlucoseReading?> = _latestReading.asStateFlow()
    private val _recentReadings = MutableStateFlow<List<GlucoseReading>>(emptyList()); val recentReadings: StateFlow<List<GlucoseReading>> = _recentReadings.asStateFlow()
    private val _injections = MutableStateFlow<List<Injection>>(emptyList()); val injections: StateFlow<List<Injection>> = _injections.asStateFlow()
    private val _meals = MutableStateFlow<List<MealEntry>>(emptyList()); val meals: StateFlow<List<MealEntry>> = _meals.asStateFlow()
    val iob: StateFlow<Double> = combine(injections, _settings, _now) { list, cfg, _ -> IOBCalculator.calculateIOB(list, cfg.diaHours) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(1000), 0.0)
    val customFoods: StateFlow<List<CustomFood>> = FoodStore.foods

    private val refreshMutex = Mutex()
    /** Re-read readings and treatments from xDrip. */
    private suspend fun refresh() {
        refreshMutex.withLock { withContext(Dispatchers.IO) { readFromXdrip() } }
    }
    private fun readFromXdrip() {
        try {
            val now = System.currentTimeMillis()
            _latestReading.value = XdripSource.latestReading()
            _recentReadings.value = XdripSource.recentReadings(RECENT_READINGS)
            _injections.value = XdripSource.injectionsSince(now - HISTORY_MS)
            _meals.value = XdripSource.mealsSince(now - HISTORY_MS)
            _now.value = now
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Could not read from xDrip", e)
        }
    }

    /** Save a treatment in xDrip, then refresh so IOB and history include it straight away. */
    private fun saveTreatment(insulin: Double, carbs: Double, timestamp: Long) {
        if (insulin <= 0 && carbs <= 0) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { writeToXdrip(insulin, carbs, timestamp) }
            refresh()
        }
    }
    private fun writeToXdrip(insulin: Double, carbs: Double, timestamp: Long) {
        try {
            XdripSource.addTreatment(insulin, carbs, timestamp)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Could not save treatment in xDrip", e)
        }
    }

    // ===== Meal tray ============================================================================
    private val _currentMealItems = MutableStateFlow<List<MealItem>>(emptyList()); val currentMealItems = _currentMealItems.asStateFlow()
    val currentMealCarbs: StateFlow<Int> = _currentMealItems.map { it.sumOf { i -> i.carbs } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), 0)
    fun addMealItem(name: String, carbs: Int, note: String = "") {
        _currentMealItems.update { it + MealItem(UUID.randomUUID().toString(), name, carbs, note) }
        _doseLogged.value = false; _doseConfirmed.value = false
        // NOTE: foods are NO LONGER auto-saved to "My Foods" on add. Saving is now an
        // explicit user action via saveFood() (a star/save affordance), so the saved list
        // stays curated instead of accumulating every one-off entry.
    }
    fun removeMealItem(id: String) { _currentMealItems.update { it.filter { item -> item.id != id } }; _doseLogged.value = false; _doseConfirmed.value = false }
    /** Explicitly save a food to "My Foods" for reuse. Returns nothing; idempotent on (name, carbs). */
    fun saveFood(name: String, carbs: Int, serve: String = "") {
        if (name.isBlank() || carbs <= 0) return
        viewModelScope.launch(Dispatchers.IO) { FoodStore.save(prefs, name.trim(), carbs, serve) }
    }
    fun deleteCustomFood(id: Long) { viewModelScope.launch(Dispatchers.IO) { FoodStore.delete(prefs, id) } }
    // Grams of carbs already logged for the CURRENT meal. Prevents double-counting when "Log carbs
    // only" is followed by recording a dose for the same meal. Reset when a new meal starts.
    private var carbsLoggedForMeal = 0
    /** Log carbs without any insulin dose. For when you've already injected or don't need insulin. */
    fun logCarbsOnly() {
        val items = _currentMealItems.value
        if (items.isEmpty()) return
        val totalCarbs = items.sumOf { it.carbs }
        // Only log carbs not already sent for this meal.
        val newCarbs = com.eveningoutpost.dexdrip.glucomate.domain.MealCarbTracker.newCarbs(totalCarbs, carbsLoggedForMeal)
        if (newCarbs <= 0) return
        saveTreatment(insulin = 0.0, carbs = newCarbs.toDouble(), timestamp = System.currentTimeMillis())
        carbsLoggedForMeal = com.eveningoutpost.dexdrip.glucomate.domain.MealCarbTracker.nextWatermark(totalCarbs, carbsLoggedForMeal)
        // Don't clear meal tray — user might still want to calculate a dose later
    }

    // ===== Food search ==========================================================================
    private val _searchQuery = MutableStateFlow(""); val searchQuery = _searchQuery.asStateFlow()
    private val _searchResults = MutableStateFlow<List<FoodResult>>(emptyList()); val searchResults = _searchResults.asStateFlow()
    private val _isSearching = MutableStateFlow(false); val isSearching = _isSearching.asStateFlow()
    private val _searchError = MutableStateFlow<String?>(null); val searchError = _searchError.asStateFlow()
    private var searchJob: Job? = null
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query; searchJob?.cancel(); _searchError.value = null
        if (query.length < 2) { _searchResults.value = emptyList(); _isSearching.value = false; return }
        _isSearching.value = true
        searchJob = viewModelScope.launch {
            delay(350)
            try {
                val response = try { api.searchV2(query) } catch (e: Exception) {
                    android.util.Log.w("FoodSearch", "V2 failed: ${e.message}, trying legacy")
                    api.searchLegacy(query)
                }
                val results = response.products.mapNotNull { it.toFoodResult() }.rankForQuery(query).take(25)
                _searchResults.value = results
                if (com.eveningoutpost.dexdrip.BuildConfig.DEBUG) android.util.Log.d("FoodSearch", "'$query' → ${results.size} relevant of ${response.products.size} fetched (${response.count} total)")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                android.util.Log.e("FoodSearch", "Search failed: ${e.message}", e)
                _searchResults.value = emptyList()
                _searchError.value = "Search failed — check connection"
            } finally { _isSearching.value = false }
        }
    }
    fun clearSearch() { _searchQuery.value = ""; _searchResults.value = emptyList(); _isSearching.value = false; _searchError.value = null; searchJob?.cancel() }

    // ===== Dose =================================================================================
    private val _manualBG = MutableStateFlow(""); val manualBG = _manualBG.asStateFlow()
    private val _doseConfirmed = MutableStateFlow(false); val doseConfirmed = _doseConfirmed.asStateFlow()
    private val _doseLogged = MutableStateFlow(false); val doseLogged = _doseLogged.asStateFlow()
    // Fork (SEC-008): a manual BG that looks like a slip is used only after "Use it anyway"
    private val _manualBGConfirmed = MutableStateFlow(false); val manualBGConfirmed = _manualBGConfirmed.asStateFlow()
    fun confirmManualBG() { _manualBGConfirmed.value = true }
    fun setManualBG(value: String) { _manualBG.value = value; _manualBGConfirmed.value = false; _doseConfirmed.value = false; _doseLogged.value = false }
    fun confirmDose() { _doseConfirmed.value = true }
    private val doseInputs = combine(currentMealCarbs, latestReading, _manualBG, _manualBGConfirmed) { carbs, reading, manual, ok -> Triple(carbs, reading, manual to ok) }
    private val doseContext = combine(injections, _settings, _now) { inj, cfg, now -> Triple(inj, cfg, now) }
    val doseResult: StateFlow<DoseCalculator.DoseResult?> = combine(doseInputs, doseContext) { (carbs, reading, manualAndOk), (inj, cfg, _) -> val (manual, manualOk) = manualAndOk; val manualBg = com.eveningoutpost.dexdrip.glucomate.domain.ManualBg.parse(manual, com.eveningoutpost.dexdrip.glucomate.domain.ManualBg.freshSensor(reading?.valueMmol, reading?.timestamp), manualOk); if (manual.isNotBlank() && manualBg == null) return@combine null; val isManual = manualBg != null; val bg = manualBg ?: reading?.valueMmol ?: 0.0; val rate = if (isManual) 0.0 else reading?.slope ?: 0.0; val age = if (isManual) 0 else reading?.let { ((System.currentTimeMillis() - it.timestamp) / 60000).toInt() } ?: 999; if (bg <= 0) null else DoseCalculator.calculate(carbs, bg, rate, inj, age, cfg) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(1000), null)
    fun recordInjection(units: Double, carbs: Int, note: String) {
        val ts = System.currentTimeMillis()
        // Only log carbs not already sent for this meal (e.g. via "Log carbs only"),
        // otherwise xDrip double-counts them.
        val newCarbs = com.eveningoutpost.dexdrip.glucomate.domain.MealCarbTracker.newCarbs(carbs, carbsLoggedForMeal)
        saveTreatment(insulin = units, carbs = if (newCarbs > 0) newCarbs.toDouble() else 0.0, timestamp = ts)
        carbsLoggedForMeal = com.eveningoutpost.dexdrip.glucomate.domain.MealCarbTracker.nextWatermark(carbs, carbsLoggedForMeal)
        _doseLogged.value = true
    }

    /** Reset all dose/meal state for a fresh meal. Called after recording or when user wants to start over. */
    fun startNewMeal() {
        _currentMealItems.value = emptyList()
        _doseLogged.value = false
        _doseConfirmed.value = false
        _correctionOnly.value = false
        _manualBG.value = ""
        carbsLoggedForMeal = 0
    }
    fun quickLogInjection(units: Double) { saveTreatment(insulin = units, carbs = 0.0, timestamp = System.currentTimeMillis()) }
    // Hypo timer with job tracking to prevent double-coroutine bug
    private val _hypoTimerRemaining = MutableStateFlow<Int?>(null); val hypoTimerRemaining = _hypoTimerRemaining.asStateFlow()
    private var hypoTimerJob: Job? = null
    fun startHypoTimer() { hypoTimerJob?.cancel(); val end = System.currentTimeMillis() + 15 * 60 * 1000; hypoTimerJob = viewModelScope.launch { while (true) { val rem = ((end - System.currentTimeMillis()) / 1000).toInt(); _hypoTimerRemaining.value = rem.coerceAtLeast(0); if (rem <= 0) break; delay(1000) } } }
    fun cancelHypoTimer() { hypoTimerJob?.cancel(); hypoTimerJob = null; _hypoTimerRemaining.value = null }
    private val _correctionOnly = MutableStateFlow(false); val correctionOnly = _correctionOnly.asStateFlow()
    fun startCorrectionOnly() { _currentMealItems.value = emptyList(); _correctionOnly.value = true; _doseLogged.value = false; _doseConfirmed.value = false; carbsLoggedForMeal = 0 }
    fun clearCorrectionOnly() { _correctionOnly.value = false }

    // ===== CSV export (90 days, from xDrip) =====================================================
    private val _exportPath = MutableStateFlow<String?>(null); val exportPath = _exportPath.asStateFlow()
    fun exportCSV() {
        _exportPath.value = null  // Reset to allow re-export
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val sb = StringBuilder()
                val fmt = java.text.SimpleDateFormat("yyyy-MM-dd,HH:mm", java.util.Locale("en", "AU"))
                val s = _settings.value
                val since = System.currentTimeMillis() - 90 * 86_400_000L
                sb.appendLine("GlucoMate AU Export")
                sb.appendLine("Generated,${fmt.format(java.util.Date())}")
                sb.appendLine("ICR,${s.icr},ISF,${s.isf},Target,${s.targetBG},DIA,${s.diaHours}h")
                sb.appendLine()
                val readings = XdripSource.readingsSince(since)
                sb.appendLine("=== GLUCOSE READINGS (${readings.size} entries) ===")
                sb.appendLine("Date,Time,mmol/L,mg/dL,Trend,Source")
                readings.forEach { r -> sb.appendLine("${fmt.format(java.util.Date(r.timestamp))},${r.valueMmol},${r.valueMgDl.toInt()},${r.slopeName},${r.source}") }
                sb.appendLine()
                val inj = XdripSource.injectionsSince(since).sortedBy { it.timestamp }
                sb.appendLine("=== INJECTIONS (${inj.size} entries) ===")
                sb.appendLine("Date,Time,Units,Carbs,Note")
                inj.forEach { i -> sb.appendLine("${fmt.format(java.util.Date(i.timestamp))},${i.units},${i.carbsWithBolus.toInt()},${i.note.replace(',', ';').replace('\n', ' ')}") }
                val filename = "glucomate_${java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale("en", "AU")).format(java.util.Date())}.csv"
                val file = java.io.File(getApplication<Application>().getExternalFilesDir(null), filename)
                file.writeText(sb.toString())
                _exportPath.value = file.absolutePath
            } catch (e: Exception) {
                _exportPath.value = "Error: ${e.message}"
            }
        }
    }
    // ===== My Foods export and import ===========================================================
    // Fork: moves saved foods in from the standalone GlucoMate app, and backs them up.
    private val _foodsMessage = MutableStateFlow<String?>(null); val foodsMessage = _foodsMessage.asStateFlow()
    fun exportFoodsTo(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _foodsMessage.value = try {
                FoodStore.load(prefs)
                val foods = FoodStore.foods.value
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: throw java.io.IOException("Could not open the file")
                out.use { it.write(com.eveningoutpost.dexdrip.glucomate.data.FoodsTransfer.encode(foods).toByteArray(Charsets.UTF_8)) }
                "✓ Saved ${foods.size} foods to the file"
            } catch (e: Exception) {
                "Export failed: ${e.message}"
            }
        }
    }
    fun importFoodsFrom(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _foodsMessage.value = try {
                val input = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: throw java.io.IOException("Could not open the file")
                val bytes = input.use { it.readBytes() }
                if (bytes.size > MAX_FOODS_FILE_BYTES) throw IllegalArgumentException("That file is too big to be a foods export")
                val foods = com.eveningoutpost.dexdrip.glucomate.data.FoodsTransfer.decode(String(bytes, Charsets.UTF_8))
                val result = FoodStore.importFoods(prefs, foods)
                "✓ Imported ${result.added} new foods" + if (result.updated > 0) ", ${result.updated} already saved" else ""
            } catch (e: Exception) {
                "Import failed: ${e.message}"
            }
        }
    }

    /**
     * Offline FSANZ (AUSNUT) search. Returns authoritative AU foods when the bundled asset
     * is present; empty otherwise (the app then relies on the curated list + Open Food Facts).
     * Loaded lazily off the main thread on first use.
     */
    fun ausnutSearch(query: String): List<com.eveningoutpost.dexdrip.glucomate.data.model.FoodEntry> =
        com.eveningoutpost.dexdrip.glucomate.data.food.AusnutFoodSource.search(query)
    val ausnutAvailable: Boolean get() = com.eveningoutpost.dexdrip.glucomate.data.food.AusnutFoodSource.isAvailable

    val appPackageName: String = app.packageName
    private val _tir = MutableStateFlow(0.0); val tir = _tir.asStateFlow()
    init {
        viewModelScope.launch { while (true) { refresh(); delay(REFRESH_MS) } }
        viewModelScope.launch(Dispatchers.IO) { while (true) { _tir.value = try { XdripSource.timeInRange(6) } catch (e: Exception) { 0.0 }; delay(60000) } }
        viewModelScope.launch(Dispatchers.IO) { FoodStore.load(prefs) }
        // Load the offline FSANZ food table (no-op if the asset isn't bundled yet).
        viewModelScope.launch(Dispatchers.IO) { com.eveningoutpost.dexdrip.glucomate.data.food.AusnutFoodSource.ensureLoaded(app) }
    }

    companion object {
        private const val TAG = "GlucoMate"
        private const val REFRESH_MS = 15_000L
        private const val RECENT_READINGS = 73                 // what GlucoMate's chart asked for
        private const val HISTORY_MS = 7 * 86_400_000L         // treatments shown and used for IOB
        private const val MAX_FOODS_FILE_BYTES = 5_000_000
    }
}
data class MealItem(val id: String, val name: String, val carbs: Int, val note: String = "")
