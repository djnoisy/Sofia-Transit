package bg.sofia.transit.ui.nearby

import bg.sofia.transit.util.FileLogger
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bg.sofia.transit.data.repository.ArrivalInfo
import bg.sofia.transit.data.repository.GtfsRepository
import bg.sofia.transit.data.repository.LineAtStop
import bg.sofia.transit.data.repository.RealtimeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The board: the arrivals, whether a load runs, whether one has ended with
 * arrivals known ([loaded]: before, "none" is not known — the owner,
 * 29 Nov 2026: "Няма пристигащи…" was shown while loading), and whether
 * none could be loaded yet ([failed]).
 */
data class StopArrivalsState(
    val arrivals: List<ArrivalInfo> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val failed: Boolean = false
)

@HiltViewModel
class StopArrivalsViewModel @Inject constructor(
    private val gtfsRepo: GtfsRepository,
    private val realtimeRepo: RealtimeRepository
) : ViewModel() {

    companion object { private const val TAG = "StopArrivalsVM" }

    private val _state = MutableStateFlow(StopArrivalsState())
    val state: StateFlow<StopArrivalsState> = _state

    private val _error = MutableSharedFlow<String>()
    val error: SharedFlow<String> = _error

    /** The lines' official colours, for the badges; none if they cannot be read. */
    suspend fun routeColors(): Map<String, String> = try {
        if (!gtfsRepo.dataReady.value) gtfsRepo.dataReady.first { it }
        gtfsRepo.getRouteColors()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FileLogger.w(TAG, "Could not load route colours: ${e.message}")
        emptyMap()
    }

    /**
     * A board row's line at this stop, for its options: the route its
     * direction takes through the stop and the pole it calls at
     * (GtfsRepository.lineAtStop); null when the line has no timetable here.
     */
    suspend fun lineAtStop(info: ArrivalInfo, stopId: String): LineAtStop? = try {
        if (!gtfsRepo.dataReady.value) gtfsRepo.dataReady.first { it }
        gtfsRepo.lineAtStop(info.routeId, info.headsign, stopId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FileLogger.w(TAG, "Line at stop failed: ${e.message}")
        null
    }

    private var loadJob: kotlinx.coroutines.Job? = null

    fun loadArrivals(stopId: String, stopCode: String? = null) {
        FileLogger.i(TAG, "loadArrivals called for stopId='$stopId' code='$stopCode'")
        _state.value = _state.value.copy(loading = true)

        // The last asked for counts: one still waiting (an import, a minute
        // and more) dropped, not to put back older arrivals over newer.
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                // Wait for any import in progress before reading.
                //
                // An import empties the tables and refills them, so a read
                // that lands in the middle finds nothing where it expects a
                // line's number or a stop's name — and the board then shows
                // the internal identifier instead, "A220" in place of bus 184.
                // The Stops list already waited on this; the arrivals board
                // did not, which is why the fault appeared only there and only
                // while data was being refreshed.
                if (!gtfsRepo.dataReady.value) {
                    FileLogger.i(TAG, "Import in progress — waiting before reading")
                    gtfsRepo.dataReady.first { it }
                }

                val arrivals = gtfsRepo.getArrivalsForStopCode(
                    stopCode = stopCode,
                    primaryStopId = stopId,
                    realtimeRepo = realtimeRepo
                )
                FileLogger.i(TAG, "Got ${arrivals.size} arrivals for $stopId (code $stopCode)")
                if (arrivals.isNotEmpty()) {
                    arrivals.take(3).forEachIndexed { i, a ->
                        FileLogger.i(TAG, "  [$i] line=${a.routeShortName} → ${a.headsign}: ${a.arrivals.joinToString()}")
                    }
                }
                _state.value = StopArrivalsState(
                    arrivals = arrivals,
                    loading  = false,
                    loaded   = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FileLogger.e(TAG, "Error loading arrivals: ${e.message}", e)
                // Failed: the arrivals shown before, if any, kept; else said so.
                _state.value = _state.value.copy(loading = false, failed = !_state.value.loaded)
                _error.emit("Грешка при зареждане: ${e.message ?: "няма връзка"}")
            }
        }
    }
}
