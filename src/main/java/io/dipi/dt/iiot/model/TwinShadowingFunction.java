package io.dipi.dt.iiot.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dipi.dt.iiot.metrics.MetricsManager;
import io.dipi.dt.iiot.odte.OdteManager;
import io.dipi.dt.iiot.odte.OdteResultDescription;
import io.dipi.dt.iiot.process.DigitalTwinConfiguration;
import io.dipi.dt.iiot.state.AccelerometerMeasurement;
import it.wldt.adapter.digital.event.DigitalActionWldtEvent;
import it.wldt.adapter.physical.PhysicalAssetDescription;
import it.wldt.adapter.physical.event.PhysicalAssetEventWldtEvent;
import it.wldt.adapter.physical.event.PhysicalAssetPropertyWldtEvent;
import it.wldt.adapter.physical.event.PhysicalAssetRelationshipInstanceCreatedWldtEvent;
import it.wldt.adapter.physical.event.PhysicalAssetRelationshipInstanceDeletedWldtEvent;
import it.wldt.core.engine.LifeCycleState;
import it.wldt.core.model.ShadowingFunction;
import it.wldt.core.state.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

/**
 * Authors:
 *          Marco Picone, Ph.D. (picone.m@gmail.com)
 * Date: 01/09/2023
 * Project: White Label Digital Twin Java Framework - (whitelabel-digitaltwin)
 */
public class TwinShadowingFunction extends ShadowingFunction {

    private final static Logger logger = LoggerFactory.getLogger(TwinShadowingFunction.class);

    public static final String ACCELEROMETER_PROPERTY_ID = "accelerometer";

    private ObjectMapper objectMapper = null;

    private static long startTimestampMs = Long.MAX_VALUE;
    private static long endTimestampMs = Long.MIN_VALUE;

    private DigitalTwinConfiguration dtConfiguration = null;

    public TwinShadowingFunction(String id, DigitalTwinConfiguration dtConfiguration) {
        super(id);
        this.objectMapper = new ObjectMapper();
        this.dtConfiguration = dtConfiguration;
    }

    //// Shadowing Function Management Callbacks ////

    @Override
    protected void onCreate() {

    }

    @Override
    protected void onStart() {
        startPeriodicSyncStateMonitoring(this.dtConfiguration.getUnBoundThresholdMs());
    }

    @Override
    protected void onStop() {

    }

    //// Bound LifeCycle State Management Callbacks ////

    @Override
    protected void onDigitalTwinBound(Map<String, PhysicalAssetDescription> adaptersPhysicalAssetDescriptionMap) {

        try{

            logger.info("[TestShadowingFunction] -> onDigitalTwinBound(): " + adaptersPhysicalAssetDescriptionMap);

            // NEW in 0.3.0 -> Start DT State Change Transaction
            this.digitalTwinStateManager.startStateTransaction();

            //Iterate over all the received PAD from connected Physical Adapters
            adaptersPhysicalAssetDescriptionMap.values().forEach(pad -> {

                pad.getProperties().forEach(property -> {
                    try {

                        //Check property Key and type
                        if(property.getKey().equals(ACCELEROMETER_PROPERTY_ID)
                                && property.getInitialValue() != null
                                &&  property.getInitialValue() instanceof String) {

                            //Instantiate a new DT State Property of the right type, the same key and initial value
                            DigitalTwinStateProperty<AccelerometerMeasurement> dtStateProperty = new DigitalTwinStateProperty<>(property.getKey(),new AccelerometerMeasurement());

                            //Create and write the property on the DT's State
                            this.digitalTwinStateManager.createProperty(dtStateProperty);

                            //Start observing the variation of the physical property in order to receive notifications
                            //Without this call the Shadowing Function will not receive any notifications or callback about
                            //incoming physical property of the target type and with the target key
                            this.observePhysicalAssetProperty(property);

                            System.out.println("[TestShadowingFunction] -> onDigitalTwinBound() -> Property Created & Observed:" + property.getKey());
                        }

                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });

            });

            // NEW in 0.3.0 -> Commit DT State Change Transaction to apply the changes on the DT State and notify about the change
            this.digitalTwinStateManager.commitStateTransaction();

            //Start observation to receive all incoming Digital Action through active Digital Adapter
            //Without this call the Shadowing Function will not receive any notifications or callback about
            //incoming request to execute an exposed DT's Action
            observeDigitalActionEvents();

            //Notify the DT Core that the Bounding phase has been correctly completed and the DT has evaluated its
            //internal status according to what is available and declared through the Physical Adapters
            notifyShadowingSync();

        }catch (Exception e){
            e.printStackTrace();
        }
    }

    @Override
    protected void onDigitalTwinUnBound(Map<String, PhysicalAssetDescription> map, String s) {

    }

    @Override
    protected void onPhysicalAdapterBidingUpdate(String s, PhysicalAssetDescription physicalAssetDescription) {

    }

    //// Physical Property Variation Callback ////

    @Override
    protected void onPhysicalAssetPropertyVariation(PhysicalAssetPropertyWldtEvent<?> physicalAssetPropertyWldtEvent) {

        try {

            logger.info("[TestShadowingFunction] -> onPhysicalAssetPropertyVariation() -> Variation on Property :{}", physicalAssetPropertyWldtEvent.getPhysicalPropertyId());

            logger.info("[TestShadowingFunction] -> Property: {} - New Value: {}",
                    physicalAssetPropertyWldtEvent.getPhysicalPropertyId(),
                    physicalAssetPropertyWldtEvent.getBody());

            // Deserialize Accelerometer Property Variation
            if(physicalAssetPropertyWldtEvent.getPhysicalPropertyId().equals(ACCELEROMETER_PROPERTY_ID) && physicalAssetPropertyWldtEvent.getBody() instanceof String){

                Optional<AccelerometerMeasurement> measurementOptional = deserializeAccelerometerRawData((String) physicalAssetPropertyWldtEvent.getBody());

                if(measurementOptional.isPresent()){

                    long startProcessingTimeMs = System.currentTimeMillis();

                    AccelerometerMeasurement accelerometerMeasurement = measurementOptional.get();

                    //Update Digital Twin State
                    this.digitalTwinStateManager.startStateTransaction();

                    // Update Property Value
                    this.digitalTwinStateManager.updateProperty(new DigitalTwinStateProperty<>(
                            physicalAssetPropertyWldtEvent.getPhysicalPropertyId(),
                            accelerometerMeasurement));

                    //NEW from 0.3.0 -> Commit State Transaction
                    this.digitalTwinStateManager.commitStateTransaction();

                    // Process Entanglement Observation
                    processEntanglementObservation(accelerometerMeasurement.getTimestamp());

                    long endProcessingTimeMs = System.currentTimeMillis();
                    long processingTimeMs = endProcessingTimeMs - startProcessingTimeMs;

                    // Update Metrics with the Shadowing Computation Time
                    MetricsManager.getInstance().addShadowingComputationTimeSec(processingTimeMs);

                    logger.info("[TestShadowingFunction] -> Computations Time: {} ms", processingTimeMs);

                    logger.info("[TestShadowingFunction] -> onPhysicalAssetPropertyVariation() -> DT State UPDATE Property: {}", physicalAssetPropertyWldtEvent.getPhysicalPropertyId());

                }
                else
                    logger.error("[TestShadowingFunction] -> Error Handling Physical Variation ! Measurement Optional is Empty ...");
            }
            else
                logger.error("[TestShadowingFunction] -> Error Handling Physical Variation ! Property Id or Body Type Error ...");

        } catch (Exception e) {
            logger.error("[TestShadowingFunction] -> Exception Handling Physical Variation ! ErrorMsg: {}", e.getLocalizedMessage());
        }

    }

    //// Physical Event Notification Callback ////

    @Override
    protected void onPhysicalAssetEventNotification(PhysicalAssetEventWldtEvent<?> physicalAssetEventWldtEvent) {
        /*
        try {

            logger.info("[TestShadowingFunction] -> onPhysicalAssetPropertyVariation() -> Notification for Event :" + physicalAssetEventWldtEvent.getPhysicalEventKey());

            this.digitalTwinStateManager.notifyDigitalTwinStateEvent(new DigitalTwinStateEventNotification<>(
                    physicalAssetEventWldtEvent.getPhysicalEventKey(),
                    physicalAssetEventWldtEvent.getBody(),
                    physicalAssetEventWldtEvent.getCreationTimestamp()));

            logger.info("[TestShadowingFunction] -> onPhysicalAssetPropertyVariation() -> DT State Notification for Event:" + physicalAssetEventWldtEvent.getPhysicalEventKey());

        } catch (Exception e) {
            e.printStackTrace();
        }
        */
    }

    //// Physical Relationships Notification Callbacks ////

    @Override
    protected void onPhysicalAssetRelationshipEstablished(PhysicalAssetRelationshipInstanceCreatedWldtEvent<?> physicalAssetRelationshipInstanceCreatedWldtEvent) {
        /*
        try{

            if(physicalAssetRelationshipInstanceCreatedWldtEvent != null
                    && physicalAssetRelationshipInstanceCreatedWldtEvent.getBody() != null){

                PhysicalAssetRelationshipInstance<?> paRelInstance = physicalAssetRelationshipInstanceCreatedWldtEvent.getBody();

                if(paRelInstance.getTargetId() instanceof String){

                    String relName = paRelInstance.getRelationship().getName();
                    String relKey = paRelInstance.getKey();
                    String relTargetId = (String)paRelInstance.getTargetId();

                    DigitalTwinStateRelationshipInstance<String> instance = new DigitalTwinStateRelationshipInstance<String>(relName, relTargetId, relKey);

                    //Update Digital Twin State
                    //NEW from 0.3.0 -> Start State Transaction
                    this.digitalTwinStateManager.startStateTransaction();

                    this.digitalTwinStateManager.addRelationshipInstance(instance);

                    //NEW from 0.3.0 -> Commit State Transaction
                    this.digitalTwinStateManager.commitStateTransaction();
                }
            }
        }catch (Exception e){
            e.printStackTrace();
        }
        */
    }

    @Override
    protected void onPhysicalAssetRelationshipDeleted(PhysicalAssetRelationshipInstanceDeletedWldtEvent<?> physicalAssetRelationshipInstanceDeletedWldtEvent) {

    }

    //// Digital Action Received Callbacks ////

    @Override
    protected void onDigitalActionEvent(DigitalActionWldtEvent<?> digitalActionWldtEvent) {
        /*
        try {
            this.publishPhysicalAssetActionWldtEvent(digitalActionWldtEvent.getActionKey(), digitalActionWldtEvent.getBody());
        } catch (Exception e) {
            e.printStackTrace();
        }
         */
    }

    private Optional<AccelerometerMeasurement> deserializeAccelerometerRawData(String jsonString){

        try {

            // Build a JsonNode from the input String
            JsonNode rootNode = objectMapper.readTree(jsonString);

            // Extract individual fields
            String id = rootNode.path("id").asText();
            JsonNode valueNode = rootNode.path("value");
            double accelX = valueNode.path("accel_x").asDouble();
            double accelY = valueNode.path("accel_y").asDouble();
            double accelZ = valueNode.path("accel_z").asDouble();
            long lastUpdateTimeMs = rootNode.path("last_update_time_ms").asLong();

            // Create a new AccelerometerMeasurement object
            AccelerometerMeasurement measurement = new AccelerometerMeasurement(lastUpdateTimeMs, accelX, accelY, accelZ);

            // Return the object with the Optional
            return Optional.of(measurement);

        } catch (Exception e) {
            logger.error("Error parsing Accelerometer Data ! Msg: {}", e.getLocalizedMessage());
            return Optional.empty();
        }
    }

    private void startPeriodicSyncStateMonitoring(long unBoundThresholdMs){

        try{
            TimerTask task = new TimerTask() {
                public void run() {

                    long diff = System.currentTimeMillis() - MetricsManager.getInstance().getLastObservationTimestampMs();

                    Optional<HashMap<Long, Double>> timelinessMapOptional = loadTimelinessValuesInRange(dtConfiguration.getOdteSlidingWindowSec());

                    if(timelinessMapOptional.isPresent() && !timelinessMapOptional.get().isEmpty()){

                        HashMap<Long, Double> timelinessMap = timelinessMapOptional.get();
                        logger.info("ODTE -> Correctly Loaded Timeliness Map of {} elements !", timelinessMap.size());

                        //Computing ODTE Value with the target array of timeliness values and the target timeliness in Sec
                        Optional<OdteResultDescription> computedOdteOptional = OdteManager.getInstance().computeOdte(
                                new ArrayList<>(timelinessMap.values()),
                                dtConfiguration.getOdteDesiredTimelinessSec(),
                                dtConfiguration.getOdteExpectedMsgSec(),
                                dtConfiguration.getOdteSlidingWindowSec());

                        if(computedOdteOptional.isPresent()) {
                            logger.info("ODTE -> New Value: {}", computedOdteOptional.get());

                            //Publish ODTE Metrics
                            MetricsManager.getInstance().setDigitalTwinOdteValue(computedOdteOptional.get());

                            double odteValue = computedOdteOptional.get().getOdte();

                            //Check DT State according to the computed ODTE

                            if(odteValue >= dtConfiguration.getOdteTargetPercentile() && (
                                    MetricsManager.getInstance().getDigitalTwinLifeCycleStateGaugeValue() == MetricsManager.lifeCycleStateToInt(LifeCycleState.BOUND) ||
                                            MetricsManager.getInstance().getDigitalTwinLifeCycleStateGaugeValue() == MetricsManager.lifeCycleStateToInt(LifeCycleState.NOT_SYNCHRONIZED))
                            )
                                MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.SYNCHRONIZED);

                            if(MetricsManager.getInstance().getDigitalTwinLifeCycleStateGaugeValue() == MetricsManager.lifeCycleStateToInt(LifeCycleState.SYNCHRONIZED) &&  odteValue < dtConfiguration.getOdteTargetPercentile())
                                MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.NOT_SYNCHRONIZED);


                            if(MetricsManager.getInstance().getDigitalTwinLifeCycleStateGaugeValue() == MetricsManager.lifeCycleStateToInt(LifeCycleState.NOT_SYNCHRONIZED) && diff > unBoundThresholdMs)
                                MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.UN_BOUND);
                        }
                        else
                            logger.error("ODTE -> Error computing ! EMPTY Result");

                    }
                    else{
                        logger.error("ODTE -> Error loading Timeliness values in range ({} sec) Data Map is Null or EMPTY !", dtConfiguration.getOdteSlidingWindowSec());
                    }

                }
            };

            Timer timer = new Timer("State Monitoring Timer");
            long delay = 1000L;
            timer.schedule(task, delay, delay);

        }catch (Exception e){
            e.printStackTrace();
        }
    }

    private Optional<HashMap<Long, Double>> loadTimelinessValuesInRange(long slidingWindowSizeSec){

        try{

            startTimestampMs = Long.MAX_VALUE;
            endTimestampMs = Long.MIN_VALUE;

            long currentTimestamp = System.currentTimeMillis();

            ConcurrentMap<Long, Double> cacheMap = MetricsManager.getInstance().getTimelinessCache().asMap();
            //logger.info("CACHE MAP SIZE: {}", cacheMap.size());

            HashMap<Long, Double> timelinessValuesMap = new HashMap<>();

            cacheMap.forEach((observationTimestamp, observationSec) -> {
                if(observationTimestamp <= currentTimestamp && observationTimestamp >= (currentTimestamp - TimeUnit.SECONDS.toMillis(slidingWindowSizeSec))) {
                    timelinessValuesMap.put(observationTimestamp, observationSec);

                    if(observationTimestamp < startTimestampMs)
                        startTimestampMs = observationTimestamp;

                    if(observationTimestamp > endTimestampMs)
                        endTimestampMs = observationTimestamp;
                }
            });

            LocalDateTime startDate = Instant.ofEpochMilli(startTimestampMs).atZone(ZoneId.of("UTC")).toLocalDateTime();
            LocalDateTime endDate = Instant.ofEpochMilli(endTimestampMs).atZone(ZoneId.of("UTC")).toLocalDateTime();

            logger.debug("CACHE Size: {} RANGE: From: {} To: {}", timelinessValuesMap.size(),
                    startDate.format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")),
                    endDate.format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")));

            return Optional.of(timelinessValuesMap);

        } catch (Exception e){
            logger.error("Error checking ODTE Values: {}", e.getLocalizedMessage());
            e.printStackTrace();
            return Optional.empty();
        }
    }

    public static List<Integer> primeNumbersBruteForce(int n) {
        List<Integer> primeNumbers = new LinkedList<>();
        for (int i = 2; i <= n; i++) {
            if (isPrimeBruteForce(i)) {
                primeNumbers.add(i);
            }
        }
        return primeNumbers;
    }
    public static boolean isPrimeBruteForce(int number) {
        for (int i = 2; i < number; i++) {
            if (number % i == 0) {
                return false;
            }
        }
        return true;
    }

    private void processEntanglementObservation(long physicalTimestamp){

        //Emulate State Computation
        primeNumbersBruteForce(dtConfiguration.getPrimeNumbersComputationCount());

        long entanglementObservation = System.currentTimeMillis() - physicalTimestamp;

        double secDelay = (double)entanglementObservation/1000.0;

        logger.info("Entanglement Observations Sec: {}", secDelay);

        MetricsManager.getInstance().addObservationDelaySec(physicalTimestamp, secDelay);

    }

}
