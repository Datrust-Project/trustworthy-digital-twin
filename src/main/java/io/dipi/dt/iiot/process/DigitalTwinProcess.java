package io.dipi.dt.iiot.process;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.dipi.dt.iiot.digital.ConsoleDigitalAdapter;
import io.dipi.dt.iiot.logger.DemoEventLogger;
import io.dipi.dt.iiot.management.HttpConfigurationHandler;
import io.dipi.dt.iiot.management.HttpMetricsFolderHandler;
import io.dipi.dt.iiot.management.HttpMetricsHandler;
import io.dipi.dt.iiot.management.HttpMetricsSingleFileHandler;
import io.dipi.dt.iiot.metrics.MetricsManager;
import io.dipi.dt.iiot.model.LifeCycleMonitor;
import io.dipi.dt.iiot.model.TwinShadowingFunction;
import io.undertow.Undertow;
import io.undertow.server.HttpHandler;
import io.undertow.server.RoutingHandler;
import io.undertow.util.Methods;
import it.wldt.adapter.http.digital.adapter.HttpDigitalAdapter;
import it.wldt.adapter.http.digital.adapter.HttpDigitalAdapterConfiguration;
import it.wldt.adapter.mqtt.physical.MqttPhysicalAdapter;
import it.wldt.adapter.mqtt.physical.MqttPhysicalAdapterConfiguration;
import it.wldt.core.engine.DigitalTwin;
import it.wldt.core.engine.DigitalTwinEngine;
import it.wldt.core.event.WldtEventBus;

import java.io.File;
import java.util.function.Function;

/**
 * Main class to build and test a demo Digital Twin with the created physical and digital adapters
 *
 * @author Marco Picone, Ph.D. (picone.m@gmail.com)
 */
public class DigitalTwinProcess {

    private static final String DT_CONFIGURATION_FILE = "dt_conf.yaml";

    private static DigitalTwinConfiguration digitalTwinConfiguration = null;

    private static HttpConfigurationHandler httpConfigurationHandler = null;

    public static void main(String[] args)  {
        try{

            // Read Digital Twin Configuration
            digitalTwinConfiguration = readConfigurationFile();

            if(digitalTwinConfiguration == null)
                return;

            //Initialize Prometheus Metrics
            initPrometheusMetrics(digitalTwinConfiguration);

            //Update starting expected Msgrate
            MetricsManager.getInstance().setExpectedMessageRateValue(digitalTwinConfiguration.getExpectedMsgSec());

            //Update Physical Asset Uptime
            MetricsManager.getInstance().setPhysicalAssetUptimeValue(1.0);

            Thread.sleep(5000);

            // Create the new Digital Twin
            DigitalTwin digitalTwin = new DigitalTwin(
                    digitalTwinConfiguration.getDigitalTwinId(),
                    new TwinShadowingFunction("iiot-device-shadowing-function", digitalTwinConfiguration)
            );

            // MQTT Physical Adapter
            digitalTwin.addPhysicalAdapter(buildMqttPhysicalAdapter());

            // Add Digital Adapters
            //digitalTwin.addDigitalAdapter(buildConsoleDigitalAdapter());
            digitalTwin.addDigitalAdapter(buildHttpDigitalAdapter(digitalTwin));

            // Add Digital Twin Life Cycle Listener
            digitalTwin.addLifeCycleListener(new LifeCycleMonitor());

            // Create the Digital Twin Engine
            DigitalTwinEngine digitalTwinEngine = new DigitalTwinEngine();

            // Add the Digital Twin to the Engine
            digitalTwinEngine.addDigitalTwin(digitalTwin);

            // Set a new Event-Logger to a Custom One that we created with the class 'DemoEventLogger'
            WldtEventBus.getInstance().setEventLogger(new DemoEventLogger());

            // Start Management Interface
            startManagementInterface();

            // Start all the DTs registered on the engine
            digitalTwinEngine.startAll();

        }catch (Exception e){
            e.printStackTrace();
        }
    }

    private static MqttPhysicalAdapter buildMqttPhysicalAdapter(){

        try{

            String targetTopic = String.format("device/%s/sensor/sensor_accel/telemetry", digitalTwinConfiguration.getTargetDeviceId());

            // Create an instance of MqttPhysicalAdapterConfiguration
            MqttPhysicalAdapterConfiguration config = MqttPhysicalAdapterConfiguration.builder(digitalTwinConfiguration.getPhysicalMqttBrokerAddress(), digitalTwinConfiguration.getPhysicalMqttBrokerPort())
                    .addPhysicalAssetPropertyAndTopic(TwinShadowingFunction.ACCELEROMETER_PROPERTY_ID,
                            "",
                            targetTopic,
                            Function.identity())
                    .build();

            // Create an instance of the MQTT Physical Adapter using the defined configuration

            return new MqttPhysicalAdapter("mqtt-pa", config);

        }catch (Exception e){
            e.printStackTrace();
        }

        return null;
    }

    private static ConsoleDigitalAdapter buildConsoleDigitalAdapter(){
        try {
            // Create an instance of ConsoleDigitalAdapter
            return new ConsoleDigitalAdapter();
        }catch (Exception e){
            e.printStackTrace();
        }

        return null;
    }

    private static HttpDigitalAdapter buildHttpDigitalAdapter(DigitalTwin digitalTwin){
        try{
            HttpDigitalAdapterConfiguration config = new HttpDigitalAdapterConfiguration("http-digital-adapter", "0.0.0.0", 3000);
            return new HttpDigitalAdapter(config, digitalTwin);
        }catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }

    private static void initPrometheusMetrics(DigitalTwinConfiguration dtConfiguration){

        //Enable Prometheus HTTP Server Monitoring & Configure Metrics Type
        MetricsManager.getInstance().setObservationBucketStart(dtConfiguration.getObservationBucketStart());
        MetricsManager.getInstance().setObservationBucketWidth(dtConfiguration.getObservationBucketWidth());
        MetricsManager.getInstance().setObservationBucketCount(dtConfiguration.getObservationBucketCount());
        MetricsManager.getInstance().setObservationBucketType(dtConfiguration.getObservationBucketType());
        MetricsManager.getInstance().init(dtConfiguration.getDigitalTwinId());

        //Expose Prometheus Metrics through dedicated HTTP Server
        MetricsManager.getInstance().exposeHttpServer(dtConfiguration.getPrometheusHttpApiPort());
    }

    private static HttpHandler getBasicRoutes() {
        return new RoutingHandler()
                .add(Methods.GET, "/metrics", new HttpMetricsHandler())
                .add(Methods.GET, "/metrics/{folderId}", new HttpMetricsFolderHandler())
                .add(Methods.GET,"/metrics/{folderId}/{fileId}", new HttpMetricsSingleFileHandler())
                .add(Methods.GET, "/conf", httpConfigurationHandler)
                .add(Methods.PUT, "/conf", httpConfigurationHandler);
    }

    private static void startManagementInterface(){

        try{

            //Create HTTP Configuration Handler
            httpConfigurationHandler = new HttpConfigurationHandler(digitalTwinConfiguration);

            Undertow server = Undertow.builder().addHttpListener(digitalTwinConfiguration.getHttpApiPort(), "0.0.0.0", getBasicRoutes()).build();
            server.start();
        }catch (Exception e){
            e.printStackTrace();
        }
    }

    private static DigitalTwinConfiguration readConfigurationFile() {
        try{
            File file = new File(DT_CONFIGURATION_FILE);
            ObjectMapper om = new ObjectMapper(new YAMLFactory());
            return om.readValue(file, DigitalTwinConfiguration.class);
        }catch (Exception e){
            e.printStackTrace();
            return null;
        }
    }
}
