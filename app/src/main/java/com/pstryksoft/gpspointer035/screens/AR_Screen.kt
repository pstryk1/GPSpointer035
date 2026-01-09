package com.pstryksoft.gpspointer035.screens

import android.util.Log
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.CompassCalibration
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import io.github.sceneview.ar.ARScene
import io.github.sceneview.math.Position
import io.github.sceneview.model.ModelInstance
import io.github.sceneview.node.Node

import com.google.android.filament.Engine
import com.google.android.gms.maps.model.LatLng
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState

import com.pstryksoft.gpspointer035.MainViewModel
import com.pstryksoft.gpspointer035.R
import com.pstryksoft.gpspointer035.ar.arePosesSimilar
import com.pstryksoft.gpspointer035.ar.createAnchorNode
import com.pstryksoft.gpspointer035.ar.createCompassNode
import com.pstryksoft.gpspointer035.ar.createCrosshairNode
import com.pstryksoft.gpspointer035.ar.createLineMeasurementNodes
import com.pstryksoft.gpspointer035.ar.createPointNode
import com.pstryksoft.gpspointer035.ar.createPolygonMeasurementNodes
import com.pstryksoft.gpspointer035.ar.extractYawDeg
import com.pstryksoft.gpspointer035.ar.latLngToPose
import com.pstryksoft.gpspointer035.ar.normalize
import com.pstryksoft.gpspointer035.database.Geometry
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.ar.arcore.rotation
import io.github.sceneview.ar.node.ARCameraNode
import io.github.sceneview.ar.rememberARCameraNode
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.loaders.ModelLoader

import io.github.sceneview.rememberCollisionSystem
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNode
import io.github.sceneview.rememberNodes
import io.github.sceneview.rememberOnGestureListener
import io.github.sceneview.rememberScene
import io.github.sceneview.rememberView


@Composable
fun AR_Screen(viewModel: MainViewModel){

    val context = LocalContext.current

    val originLocation by remember { mutableStateOf(viewModel.currentLocation) }

    val engine = rememberEngine()
    val scene = rememberScene(engine)
    val view = rememberView(engine)
    val frame = remember { mutableStateOf<Frame?>(null) }
    val sessionState = remember { mutableStateOf<Session?>(null) }

    val modelLoader = rememberModelLoader(engine)
    val materialLoader = rememberMaterialLoader(engine)
    val modelPools = remember { mutableMapOf<String, MutableList<ModelInstance>>() }

    val collisionSystem = rememberCollisionSystem(view)
    val trackingFailureReason = remember { mutableStateOf<TrackingFailureReason?>(null) }


    val cameraNode = rememberARCameraNode(engine)
    val childNodes = rememberNodes()

    val worldNode = rememberNode(engine)
    worldNode.position = Float3(0f, 0f, 0f)

    val compassNode = rememberNode(engine)
    compassNode.parent = worldNode
    createCompassNode(
        compassNode = compassNode,
        modelLoader = modelLoader,
        modelPools = modelPools
    )

    val crosshairNode = rememberNode(engine)

    createCrosshairNode(
        crosshairNode = crosshairNode,
        modelLoader = modelLoader,
        modelPools = modelPools
    )

    childNodes += crosshairNode


    LaunchedEffect(Unit) {
        viewModel.measurementPoints = mutableListOf(mutableListOf())
        viewModel.measurementsNumber = 0
    }

    LaunchedEffect(viewModel.arSessionIsTracking) {

        if(viewModel.arSessionIsTracking){

            viewModel.rotation = Float3(0f, viewModel.meanAzimuth, 0f)
            worldNode.rotation = viewModel.rotation!!

            childNodes += worldNode

        }
    }


    Surface(
        modifier = Modifier,
        color = colorResource(R.color.background_dark)
    ) {

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter
        ){

            ARScene(
                modifier = Modifier.fillMaxSize(),
                childNodes = childNodes,
                engine = engine,
                scene = scene,
                view = view,
                cameraNode = cameraNode,
                materialLoader = materialLoader,
                modelLoader = modelLoader,
                collisionSystem = collisionSystem,
                planeRenderer = false,
                onTrackingFailureChanged = {
                    trackingFailureReason.value = it
                },
                onSessionUpdated = { session, updatedFrame ->

                    frame.value = updatedFrame
                    sessionState.value = session

                    compassNode.worldPosition = Position(
                        x =frame.value!!.camera.pose.tx(),
                        y =frame.value!!.camera.pose.ty() - 1.0f,
                        z =frame.value!!.camera.pose.tz()
                    )

                    crosshairNode.worldPosition = Position(
                        x =frame.value!!.camera.pose.tx(),
                        y =frame.value!!.camera.pose.ty(),
                        z =frame.value!!.camera.pose.tz()
                    )

                    crosshairNode.worldRotation = Position(
                        x =frame.value!!.camera.pose.rotation.x,
                        y =frame.value!!.camera.pose.rotation.y,
                        z =frame.value!!.camera.pose.rotation.z
                    )

                    viewModel.arSessionIsTracking = updatedFrame.camera.trackingState == TrackingState.TRACKING

                },
                sessionConfiguration = { session, config ->

                    config.depthMode = when(session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)){
                        true -> Config.DepthMode.AUTOMATIC
                        false -> Config.DepthMode.DISABLED

                    }

                    config.lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR

                },
                onGestureListener = rememberOnGestureListener(
                    onSingleTapConfirmed = { mev: MotionEvent, node: Node? ->

                        viewModel.showInfoAR = false
                        viewModel.showCalibrationButtons = false

                    }
                )
            )

            MainButtonsRow(
                viewModel = viewModel,
                engine = engine,
                sessionState = sessionState,
                frame = frame,
                modelLoader = modelLoader,
                materialLoader = materialLoader,
                modelPools = modelPools,
                cameraNode = cameraNode,
                childNodes = childNodes,
                originLocation = originLocation,
                worldNode = worldNode
            )


            RotationParametersPopUp(
                viewModel = viewModel,
                cameraNode = cameraNode
            )

            CalibrationPopUp(
                viewModel = viewModel,
                cameraNode = cameraNode,
                worldNode = worldNode,
                compassNode = compassNode
            )

            OptionsColumn(viewModel)

        }
    }

}

@Composable
fun MainButtonsRow(
    viewModel: MainViewModel,
    engine: Engine,
    sessionState: MutableState<Session?>,
    frame: MutableState<Frame?>,
    modelLoader: ModelLoader,
    materialLoader: MaterialLoader,
    modelPools: MutableMap<String, MutableList<ModelInstance>>,
    cameraNode: ARCameraNode,
    childNodes: SnapshotStateList<Node>,
    originLocation: LatLng,
    worldNode: Node,
){
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 26.dp, start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ){

        AddPointButton(
            viewModel = viewModel,
            engine = engine,
            sessionState = sessionState,
            frame = frame,
            modelLoader = modelLoader,
            materialLoader = materialLoader,
            modelPools = modelPools,
            cameraNode = cameraNode,
            childNodes = childNodes,
            type = "location"
        )

        AddPointButton(
            viewModel = viewModel,
            engine = engine,
            sessionState = sessionState,
            frame = frame,
            modelLoader = modelLoader,
            materialLoader = materialLoader,
            modelPools = modelPools,
            cameraNode = cameraNode,
            childNodes = childNodes,
            type = "inFront"
        )


        LoadPointsButton(
            viewModel = viewModel,
            engine = engine,
            sessionState = sessionState,
            materialLoader = materialLoader,
            modelLoader = modelLoader,
            modelPools = modelPools,
            originLocation = originLocation,
            worldNode = worldNode
        )

    }
}

@Composable
fun AddPointButton(
    viewModel: MainViewModel,
    engine: Engine,
    sessionState: MutableState<Session?>,
    frame: MutableState<Frame?>,
    modelLoader: ModelLoader,
    materialLoader: MaterialLoader,
    modelPools: MutableMap<String, MutableList<ModelInstance>>,
    cameraNode: ARCameraNode,
    childNodes: SnapshotStateList<Node>,
    type: String

    ){

    Box(
        modifier = Modifier
            .size(70.dp)
            .background(
                color = colorResource(R.color.background_light),
                shape = CircleShape
            )
            .clip(CircleShape)
            .clickable {

                var isPolygonClosed = false

                val pose = cameraNode.pose?.compose(
                    when(type){
                        "location" ->{
                            Pose.makeTranslation(0f, -0.25f, 0f)
                        }
                        else ->{
                            Pose.makeTranslation(0f, 0f, -1f)
                        }
                    }
                )

                if (frame.value?.camera?.trackingState == TrackingState.TRACKING) {

                    if (viewModel.measurementPoints[viewModel.measurementsNumber].size >= 3) {

                        if(arePosesSimilar(viewModel.measurementPoints[viewModel.measurementsNumber].first(), pose!!)){

                            val polygon = createPolygonMeasurementNodes(
                                viewModel = viewModel,
                                engine = engine,
                                materialLoader = materialLoader,
                                poses = viewModel.measurementPoints[viewModel.measurementsNumber],
                                modelLoader = modelLoader,
                                modelPools = modelPools,
                            )

                            childNodes += polygon

                            isPolygonClosed = true




                        }
                        else{

                            val anchor = sessionState.value?.createAnchor(pose)

                            anchor?.let {
                                val node = createAnchorNode(
                                    viewModel = viewModel,
                                    engine = engine,
                                    modelLoader = modelLoader,
                                    modelPools = modelPools,
                                    anchor = it
                                )
                                childNodes += node
                            }

                            viewModel.measurementPoints[viewModel.measurementsNumber].add(pose)
                        }

                    }else{
                        val anchor = sessionState.value?.createAnchor(pose)

                        anchor?.let {
                            val node = createAnchorNode(
                                viewModel = viewModel,
                                engine = engine,
                                modelLoader = modelLoader,
                                modelPools = modelPools,
                                anchor = it
                            )
                            childNodes += node
                        }

                        viewModel.measurementPoints[viewModel.measurementsNumber].add(pose!!)
                    }

                }

                if (viewModel.measurementPoints[viewModel.measurementsNumber].size >= 2) {


                    var start = viewModel.measurementPoints[viewModel.measurementsNumber][viewModel.measurementPoints[viewModel.measurementsNumber].lastIndex - 1]
                    var end = pose!!

                    if(isPolygonClosed) {

                        start = viewModel.measurementPoints[viewModel.measurementsNumber].last()
                        end = viewModel.measurementPoints[viewModel.measurementsNumber].first()

                        viewModel.measurementsNumber += 1
                        viewModel.measurementPoints.add(mutableListOf())

                    }


                    childNodes += createLineMeasurementNodes(
                        viewModel = viewModel,
                        engine = engine,
                        modelPools = modelPools,
                        modelLoader = modelLoader,
                        sessionState = sessionState,
                        start = start,
                        end = end
                    )

                }

            },
        contentAlignment = Alignment.Center
    ){
        Icon(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            imageVector = when(type){
                "location" -> {
                    Icons.Filled.LocationOn
                }
                else -> {
                    Icons.Filled.Add
                }
            },
            tint = Color.LightGray,
            contentDescription = null)
    }
}

@Composable
fun LoadPointsButton(
    viewModel: MainViewModel,
    engine: Engine,
    sessionState: MutableState<Session?>,
    materialLoader: MaterialLoader,
    modelLoader: ModelLoader,
    modelPools: MutableMap<String, MutableList<ModelInstance>>,
    originLocation: LatLng,
    worldNode: Node
){
    Box(
        modifier = Modifier
            .size(70.dp)
            .background(
                color = colorResource(R.color.background_light),
                shape = CircleShape
            )
            .clip(CircleShape)
            .clickable {

                Log.d("LatLngDebug", "Features: ${viewModel.currentFeatures}")

                viewModel.currentFeatures.forEach { feature ->

                    when(feature.geometry){

                        is Geometry.Point ->{

                            worldNode.addChildNode(

                                createPointNode(
                                    viewModel = viewModel,
                                    engine = engine,
                                    sessionState = sessionState,
                                    modelLoader = modelLoader,
                                    materialLoader = materialLoader,
                                    modelPools = modelPools,
                                    originLocation = originLocation,
                                    point = feature.geometry.coord
                                )
                            )
                        }

                        is Geometry.LineString ->{

                            worldNode.addChildNode(

                                createLineMeasurementNodes(
                                    viewModel = viewModel,
                                    engine = engine,
                                    modelPools = modelPools,
                                    modelLoader = modelLoader,
                                    sessionState = sessionState,
                                    start = latLngToPose(originLocation, feature.geometry.coords.first()),
                                    end = latLngToPose(originLocation, feature.geometry.coords.last())
                                )
                            )

                        }

                        is Geometry.Polygon ->{

                            feature.geometry.rings.first().forEachIndexed{ id, point ->

                                worldNode.addChildNode(

                                    createPointNode(
                                        viewModel = viewModel,
                                        engine = engine,
                                        sessionState = sessionState,
                                        modelLoader = modelLoader,
                                        materialLoader = materialLoader,
                                        modelPools = modelPools,
                                        originLocation = originLocation,
                                        point = point
                                    )
                                )

                                worldNode.addChildNode(

                                    createLineMeasurementNodes(
                                        viewModel = viewModel,
                                        engine = engine,
                                        modelPools = modelPools,
                                        modelLoader = modelLoader,
                                        sessionState = sessionState,
                                        start = latLngToPose(originLocation, point),
                                        end = when(id != feature.geometry.rings.first().lastIndex){
                                            true -> {
                                                latLngToPose(originLocation, feature.geometry.rings.first()[id+1])
                                            }
                                            false -> {
                                                latLngToPose(originLocation, feature.geometry.rings.first().first())
                                            }

                                        }
                                    )
                                )
                            }

                            val poses = mutableListOf<Pose>()

                            feature.geometry.rings.first().forEach{ point ->
                                poses.add(latLngToPose(originLocation, point))
                            }

                            worldNode.addChildNode(

                                createPolygonMeasurementNodes(
                                    viewModel = viewModel,
                                    engine = engine,
                                    materialLoader = materialLoader,
                                    poses = poses,
                                    modelLoader = modelLoader,
                                    modelPools = modelPools
                                )
                            )

                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ){
        Icon(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            imageVector = Icons.Filled.Download,
            tint = Color.LightGray,
            contentDescription = null
        )
    }
}

@Composable
fun RotationParametersPopUp(
    viewModel: MainViewModel,
    cameraNode: ARCameraNode
){
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        AnimatedVisibility(
            visible = viewModel.showInfoAR,
            enter = fadeIn(tween(800)),
            exit = fadeOut(tween(400))
        ) {
            Column(
                modifier = Modifier
                    .padding(top = 20.dp)
                    .width(170.dp)
                    .background(
                        shape = RoundedCornerShape(20.dp),
                        color = colorResource(R.color.background_light)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {

                        viewModel.showInfoAR = !viewModel.showInfoAR

                    },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ){
                Text(
                    modifier = Modifier
                        .padding(10.dp),
                    text = "Azimuth: " + String.format("%.2f", viewModel.azimuth),
                    fontSize = 17.sp,
                    color = Color.LightGray
                )

                Text(
                    modifier = Modifier
                        .padding(10.dp),
                    text = "Cam Quat: " + String.format("%.2f", normalize(extractYawDeg(cameraNode.quaternion))),
                    fontSize = 17.sp,
                    color = Color.LightGray
                )
            }
        }
    }
}

@Composable
fun CalibrationPopUp(
    viewModel: MainViewModel,
    cameraNode: ARCameraNode,
    worldNode: Node,
    compassNode: Node
){
    AnimatedVisibility(
        visible = viewModel.showCalibrationButtons,
        enter = fadeIn(tween(800)),
        exit = fadeOut(tween(400))
    ) {

        var isSceneCalibrationVisible by remember { mutableStateOf(true) }
        var isCompassCalibrationVisible by remember { mutableStateOf(true) }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            AnimatedVisibility(
                visible = isSceneCalibrationVisible,
                enter = fadeIn(tween(800)),
                exit = fadeOut(tween(800))
            ) {
                Column(
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .width(140.dp)
                        .background(
                            shape = RoundedCornerShape(20.dp),
                            color = colorResource(R.color.background_light)
                        )
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            viewModel.lastCameraQuaternion = normalize(extractYawDeg(cameraNode.quaternion))
                            isSceneCalibrationVisible = false
                        },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ){
                    Text(
                        modifier = Modifier
                            .padding(10.dp),
                        text = "Get cam quat",
                        fontSize = 17.sp,
                        color = colorResource(R.color.teal_200)
                    )
                }
            }


            AnimatedVisibility(
                visible = isCompassCalibrationVisible,
                enter = fadeIn(tween(800)),
                exit = fadeOut(tween(800))
            ) {
                Column(
                    modifier = Modifier
                        .padding(bottom = 130.dp)
                        .width(140.dp)
                        .background(
                            shape = RoundedCornerShape(20.dp),
                            color = colorResource(R.color.background_light)
                        )
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {

                            Log.d("CompassDebug", "Azimuth: ${viewModel.meanAzimuth}")
                            Log.d("CompassDebug", "Camera Rotation: ${cameraNode.rotation.y}")
                            Log.d("CompassDebug", "Camera Quaternion: ${Math.toDegrees(cameraNode.quaternion.y.toDouble()).toFloat()}")
                            Log.d("CompassDebug", "CameraYaw: ${viewModel.lastCameraQuaternion}")

                            val rotationY = viewModel.meanAzimuth + viewModel.lastCameraQuaternion

                            worldNode.rotation = Float3(0f, rotationY, 0f)
                            Log.d("CompassDebug", "RotationY: $rotationY")
                            Log.d("CompassDebug", "Rotation: ${worldNode.rotation}")

                            compassNode.isVisible = true
                            isCompassCalibrationVisible = false
                            viewModel.showCalibrationButtons = false

                        },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ){
                    Text(
                        modifier = Modifier
                            .padding(10.dp),
                        text = "Get azimuth",
                        fontSize = 17.sp,
                        color = colorResource(R.color.teal_200)
                    )
                }
            }
        }
    }
}

@Composable
fun OptionsColumn(
    viewModel: MainViewModel
){

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.End
    ) {

        Box(
            modifier = Modifier
                .padding(top = 25.dp, end = 5.dp)
                .size(45.dp)
                .background(
                    shape = CircleShape,
                    color = colorResource(R.color.background_light)
                )
                .clip(CircleShape)
                .clickable {
                    viewModel.showInfoAR = !viewModel.showInfoAR
                },
            contentAlignment = Alignment.Center
        ){
            Icon(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(7.dp),
                imageVector = Icons.Outlined.Info,
                tint = Color.LightGray,
                contentDescription = null

            )
        }

        Box(
            modifier = Modifier
                .padding(top = 10.dp, end = 5.dp)
                .size(45.dp)
                .background(
                    shape = CircleShape,
                    color = colorResource(R.color.background_light)
                )
                .clip(CircleShape)
                .clickable {
                    viewModel.showCalibrationButtons = !viewModel.showCalibrationButtons
                },
            contentAlignment = Alignment.Center
        ){
            Icon(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(7.dp),
                imageVector = Icons.Outlined.CompassCalibration,
                tint = Color.LightGray,
                contentDescription = null

            )
        }
    }

}