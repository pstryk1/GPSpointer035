package com.pstryksoft.gpspointer035

import android.annotation.SuppressLint
import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Context.SENSOR_SERVICE
import android.content.Intent
import android.database.Cursor
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationResult
import com.google.android.gms.maps.model.LatLng
import com.google.ar.core.Pose
import com.google.maps.android.SphericalUtil
import com.pstryksoft.gpspointer035.database.GeoFeature
import com.pstryksoft.gpspointer035.database.Geometry
import com.pstryksoft.gpspointer035.database.ProjectMeta
import com.pstryksoft.gpspointer035.panels.MapMode
import io.github.sceneview.math.Rotation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.Executors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt


class MainViewModel(application: Application): AndroidViewModel(application), SensorEventListener {
    private val _modelData = MutableStateFlow(0)
    val modelData = _modelData.asStateFlow()

    var currentLocation by mutableStateOf(LatLng(0.toDouble(), 0.toDouble()))
    var altitude by mutableDoubleStateOf((0.toDouble()))
    var accuracy by mutableDoubleStateOf(0.0)
    var longMesAccuracy by mutableFloatStateOf(0f)
    var longMeasurementsCount by mutableIntStateOf(0)

    var onOpenLocationZoom by mutableStateOf(true)
    var longMeasuredLocation by mutableStateOf(LatLng(0.toDouble(), 0.toDouble()))


    var geoidHeight by mutableFloatStateOf(0f)
    var pointCounter: Int = 0
    var fileName by mutableStateOf("measurement")
    var fileContent  by mutableStateOf("")
    var markers = mutableStateListOf<LatLng>(
//        LatLng(50.019795, 20.007814),
//        LatLng(50.019797, 20.007858),
//        LatLng(50.019791, 20.007779),
//        LatLng(50.019837, 20.007858)

    )

    var currentLineLength by mutableDoubleStateOf(0.0)
    var currentArea by mutableDoubleStateOf(0.0)
    var currentPerimeter by mutableDoubleStateOf(0.0)

    var angleDegrees by mutableDoubleStateOf(0.0)
    var distanceMeters by mutableDoubleStateOf(0.0)
    var altitudeMeters by mutableDoubleStateOf(0.0)
    var basePoint by mutableStateOf<LatLng>(LatLng(0.toDouble(), 0.toDouble()))
    var targetPoint by mutableStateOf<LatLng>(LatLng(0.toDouble(), 0.toDouble()))
    var bearing by mutableDoubleStateOf(0.0)





    var azimuth by mutableStateOf(0f)
    var meanAzimuth by mutableStateOf(0f)
    var lastAzimuths = mutableListOf<Float>()

    var lastCameraQuaternion by mutableStateOf(0f)


    //migracja na GeoFeatures
    var currentFeatures = mutableStateListOf<GeoFeature>(GeoFeature("0",
        Geometry.Point(LatLng(50.019714, 20.007382))
    ))

    fun addFeature(feature: GeoFeature) {
        currentFeatures += feature
    }

    fun removeFeature() {
        try {
            currentFeatures.removeAt(currentFeatures.lastIndex)
            Log.d("delete", "deleted point")
        }catch (e: IndexOutOfBoundsException){
            Log.d("delete", "list empty")
        }catch (e: Exception){
            Log.d("delete", "error: $e")
        }

    }


    var projectFeaturesMaxId by mutableIntStateOf(0)





    //DIALOGS
    var showAddProject by mutableStateOf(false)
    var noProjectDial by mutableStateOf(false)


    //project meta
    var projectIDsToLoad = mutableListOf<String>()
    var projectList = mutableStateListOf<ProjectMeta>()
    var currentProjectMeta = mutableStateOf<ProjectMeta?>(null)

    var projectID by mutableStateOf("")




    //old
    val locationList = mutableListOf<Location>()
    var isLongMesOn by mutableStateOf(false)

    var list = listOf("project1", "project2", "project3")
    var projectNames = mutableStateListOf<String>()

    var projectUri = mutableStateOf<Uri?>(null)

    var showDialog by  mutableStateOf(false)
    var polygonVisibility by mutableStateOf(false)



    var showModePanel by mutableStateOf(false)
    var currentMode by mutableStateOf(MapMode.POINT)


    var timeHour by mutableIntStateOf(0)
    var timeMinutes by mutableIntStateOf(0)
    var timeSeconds by mutableIntStateOf(0)




    var defaultModel by mutableStateOf("models/ball.glb")
    var cylinderModel by mutableStateOf("models/Cylinder.glb")

    val charWidths = mapOf(
        '0' to 0.03f,
        '1' to 0.03f,
        '2' to 0.04f,
        '3' to 0.04f,
        '4' to 0.04f,
        '5' to 0.04f,
        '6' to 0.04f,
        '7' to 0.04f,
        '8' to 0.04f,
        '9' to 0.04f,
        '.' to 0.02f,
        'm' to 0.055f,
        '²' to 0.01f,
        ' ' to 0.01f
    )

    var arSessionIsTracking by mutableStateOf(false)
    var isAzimuthReady by mutableStateOf(false)
    var isWorldNodeOriented by mutableStateOf(false)
    var showInfoAR by mutableStateOf(false)
    var showCalibrationButtons by mutableStateOf(false)

    var measurementPoints = mutableListOf<MutableList<Pose>>(mutableListOf())
    var measurementsNumber by mutableIntStateOf(0)

    var rotationCorrectionAngle by mutableStateOf<Float?>(null)
//    var rotationQuaternion by mutableStateOf<Quaternion?>(null)
    var rotation by mutableStateOf<Rotation?>(null)
    var rotationQuaternion by mutableStateOf<dev.romainguy.kotlin.math.Quaternion?>(null)

    val sensorManager: SensorManager by lazy {
        application.getSystemService(SENSOR_SERVICE) as SensorManager
    }
    val accelerometer: Sensor? by lazy {
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }
    val magnetometer: Sensor? by lazy {
        sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    }

    private val accelerometerReading = FloatArray(3)
    private val magnetometerReading = FloatArray(3)

    private val rotationMatrix = FloatArray(9)
    val orientationAngles = MutableLiveData<FloatArray>() // Używamy LiveData, by UI mogło obserwować zmiany

    init {
        startOrientationUpdates()
    }

    fun stopOrientationUpdates() {
        sensorManager.unregisterListener(this)
    }

    fun startOrientationUpdates() {

        accelerometer?.let { accel ->
            sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
        }

        magnetometer?.also { magneticField ->
            sensorManager.registerListener(this, magneticField, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {

        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {

            System.arraycopy(event.values, 0, accelerometerReading, 0, accelerometerReading.size)

        } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {

            System.arraycopy(event.values, 0, magnetometerReading, 0, magnetometerReading.size)
        }

        updateOrientationAngles()
    }

    override fun onAccuracyChanged(p0: Sensor?, p1: Int) {
        Log.d("LatLngDebug", "Accuracy changed for ${p0?.name}: $accuracy")
    }


//    private fun updateOrientationAngles() {
//
//        // 3. Pobierz macierz rotacji
//        SensorManager.getRotationMatrix(rotationMatrix, null, accelerometerReading, magnetometerReading)
//
//        // 4. Pobierz kąty orientacji z macierzy rotacji
//        val angles = FloatArray(3)
//        SensorManager.getOrientation(rotationMatrix, angles)
//
//        // 5. Zaktualizuj LiveData
//        // Kąty są w radianach, możemy je zamienić na stopnie
//
//        val degrees = angles.map { Math.toDegrees(it.toDouble()).toFloat() }.toFloatArray()
//        orientationAngles.value = degrees
//
//    }


    private fun updateOrientationAngles() {

        // 3. Pobierz macierz rotacji
        val success = SensorManager.getRotationMatrix(rotationMatrix, null, accelerometerReading, magnetometerReading)

        if (success) {

            // 4. Pobierz kąty orientacji z macierzy rotacji
            val angles = FloatArray(3)
            SensorManager.getOrientation(rotationMatrix, angles)

            // Konwersja na stopnie
            var azimuthDegrees = Math.toDegrees(angles[0].toDouble()).toFloat()

            // --- KOREKTA O DEKLINACJĘ ---
            currentLocation?.let { loc ->
                val geoField = GeomagneticField(
                    loc.latitude.toFloat(),
                    loc.longitude.toFloat(),
                    altitude.toFloat(),
                    System.currentTimeMillis()
                )

                // Pobieramy deklinację (w stopniach)
                val declination = geoField.declination

                // Północ Geograficzna = Północ Magnetyczna + Deklinacja
                azimuthDegrees += declination
            }

            // Normalizacja wyniku do przedziału 0-360 (opcjonalnie, zależy jak obracasz Node)
            azimuthDegrees = (azimuthDegrees + 360) % 360

            // Reszta kątów (Pitch, Roll) - zazwyczaj nie wymagają korekty deklinacji
            val pitch = Math.toDegrees(angles[1].toDouble()).toFloat()
            val roll = Math.toDegrees(angles[2].toDouble()).toFloat()

            // 5. Zaktualizuj LiveData poprawionym azymutem
            orientationAngles.value = floatArrayOf(azimuthDegrees, pitch, roll)
        }
    }

    override fun onCleared() {
        super.onCleared()

        stopOrientationUpdates()
    }

//    @SuppressLint("ServiceCast")
//    fun setupSensors(context: Context) {
//        // Poprawne uzyskanie SensorManager (API 23+)
//        sensorManager = context.getSystemService(SensorManager::class.java)
//
//        gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
//        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
//        magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
//    }


    val Context.dataStore by preferencesDataStore(name = "settings")
    private val WORDS_KEY = stringSetPreferencesKey("saved_words")
    private var wordsString:String = ""
    //save project name

    suspend fun saveWords(context: Context, wordsString: String) {
        context.dataStore.edit { preferences ->
            val currentWords = preferences[WORDS_KEY]?.toMutableSet() ?: mutableSetOf()

            currentWords.add(wordsString)

            preferences[WORDS_KEY] = currentWords
        }
    }

    //remove project name
    suspend fun removeWord(context: Context, wordToRemove: String) {
        context.dataStore.edit { preferences ->
            // Pobieramy bieżący zbiór słów z DataStore
            val currentWords = preferences[WORDS_KEY]?.toMutableSet() ?: mutableSetOf()

            // Usuwamy podane słowo (jeśli istnieje w zbiorze)
            currentWords.remove(wordToRemove)

            // Zapisujemy zaktualizowany zbiór z powrotem do DataStore
            preferences[WORDS_KEY] = currentWords
        }
    }


    //read project names
    fun getWords(context: Context): Flow<List<String>> {
        return context.dataStore.data
            .map { preferences ->
                val wordsString = (preferences[WORDS_KEY] ?: "").toString().filterNot { it in "[]" }
                if (wordsString.isNotEmpty()) {
                    wordsString.split(",").map { it.trim() }.toList()
                } else {
                    emptyList()
                }
            }
    }




    fun clearMarkers() {
        markers.clear()
    }



    var locationIsReadyAR by mutableStateOf(false)

    lateinit var fusedLocationProviderClient: FusedLocationProviderClient

    var locationCallback: LocationCallback = object : LocationCallback() {
        override fun onLocationResult(locationResult: LocationResult) {
            super.onLocationResult(locationResult)
            val loc = locationResult.lastLocation ?: return

            if (loc.accuracy < 40f) {
                locationIsReadyAR = true
            }

            for (location in locationResult.locations) {
                if(isLongMesOn){
                    locationList.add(location)
                    longMeasurementsCount+=1

                    val avgLat = locationList.map { it.latitude }.average()
                    val avgLon = locationList.map { it.longitude }.average()

                    val distances = locationList.map { haversineDistance(it.latitude, it.longitude, avgLat, avgLon) }
                    longMesAccuracy = distances.average().toFloat()

                }
                currentLocation = LatLng(location.latitude, location.longitude)
                altitude = location.altitude
                accuracy = location.accuracy.toDouble()
                bearing = location.bearing.toDouble()


            }
        }
    }
    var locationRequired: Boolean = false


    fun haversineDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371e3 // Promień Ziemi w metrach
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)

        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)

        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c // Odległość w metrach
    }

    //Location manager







    private lateinit var locationManager: LocationManager
    var connectedSatellitesCount = mutableIntStateOf(0)
        private set

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            super.onSatelliteStatusChanged(status)
            connectedSatellitesCount.intValue = (0 until status.satelliteCount).count { status.usedInFix(it) }
        }
    }


    fun startTrackingSatellites(context: Context) {
        locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

        // Użycie Executor do rejestracji callback
        val executor = Executors.newSingleThreadExecutor()
        try {
            locationManager.registerGnssStatusCallback(executor, gnssStatusCallback)
        } catch (e: SecurityException) {
            Toast.makeText(context, "No location permission!", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopTrackingSatellites() {
        locationManager.unregisterGnssStatusCallback(gnssStatusCallback)
    }



    fun openFile(context: Context, fileUri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(fileUri, getMimeType(fileUri.toString()))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) // Nadanie odpowiednich uprawnień
        }

        // Sprawdzenie, czy istnieje aplikacja zdolna obsłużyć ten typ intencji
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            // Obsługa sytuacji, gdy nie ma dostępnej aplikacji do otwarcia pliku
            Toast.makeText(context, "No app found to open this file", Toast.LENGTH_SHORT).show()
        }
    }

    fun readLatLngFromFile(context: Context, fileUri: Uri): MutableList<LatLng> {
        // Utwórz listę do przechowywania wyników
        val latLngList = mutableStateListOf<LatLng>()

        try {
            // Otwórz plik przy użyciu Uri
            val inputStream = context.contentResolver.openInputStream(fileUri)
            inputStream?.use { stream ->
                // Czytaj plik linia po linii
                val reader = BufferedReader(InputStreamReader(stream))
                reader.forEachLine { line ->
                    // Rozdziel dane według separatora `;`
                    val parts = line.split(";")
                    if (parts.size >= 2) {
                        // Pobierz wartości lat i lng
                        val lat = parts[0].toDoubleOrNull()
                        val lng = parts[1].toDoubleOrNull()

                        // Sprawdź, czy lat i lng są poprawnymi liczbami
                        if (lat != null && lng != null) {
                            // Dodaj nowy obiekt LatLng do listy
                            latLngList.add(LatLng(lat, lng))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Project not exist", Toast.LENGTH_SHORT).show()
        }

        return latLngList
    }

    fun calculatePolygonCentroid(points: List<LatLng>): Pair<Float, Float> {
        var latSum = 0.0
        var lngSum = 0.0

        points.forEach {
            latSum += it.latitude
            lngSum += it.longitude
        }

        val centroidLat = latSum / points.size
        val centroidLng = lngSum / points.size

        // Zwracamy centroid w postaci pary współrzędnych
        return Pair(centroidLat.toFloat(), centroidLng.toFloat())
    }

    @SuppressLint("DefaultLocale")
    fun calculateArea(points: List<LatLng>): String {
        val areaInSquareMeters = SphericalUtil.computeArea(markers)

        val areaInSquareKm = areaInSquareMeters / 1_000_000

        return String.format("%.3f",areaInSquareKm)
    }

    fun deleteFile(context: Context, fileUri: Uri): Boolean {
        return try {
            // Użyj ContentResolver do usunięcia pliku
            context.contentResolver.delete(fileUri, null, null) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false // Zwróć false w przypadku niepowodzenia
        }
    }

    private fun getMimeType(url: String): String? {
        val extension = MimeTypeMap.getFileExtensionFromUrl(url)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    }

    fun getUri(context: Context){
        if (fileName.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.filenameEmpty), Toast.LENGTH_LONG).show()
            return
        }

        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.RELATIVE_PATH
        )

        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} = ? AND ${MediaStore.Files.FileColumns.RELATIVE_PATH} = ?"
        val selectionArgs = arrayOf("$fileName.txt", "${Environment.DIRECTORY_DOCUMENTS}/")

        val cursor: Cursor? = context.contentResolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            null
        )

        val uri: Uri? = if (cursor != null && cursor.moveToFirst()) {
            val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID))
            ContentUris.withAppendedId(collection, id)
        } else {
            val contentValues = ContentValues().apply {
                put(MediaStore.Files.FileColumns.DISPLAY_NAME, "$fileName.txt")
                put(MediaStore.Files.FileColumns.MIME_TYPE, "text/plain")
                put(MediaStore.Files.FileColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS)
            }
            context.contentResolver.insert(collection, contentValues)
        }

        cursor?.close()

        if (uri != null) {
            projectUri = mutableStateOf(uri)
        }
        else{
            Toast.makeText(context, "Cannot find project", Toast.LENGTH_SHORT).show()
        }

    }





}
