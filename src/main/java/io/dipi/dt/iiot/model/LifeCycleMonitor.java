package io.dipi.dt.iiot.model;

import io.dipi.dt.iiot.metrics.MetricsManager;
import it.wldt.adapter.physical.PhysicalAssetDescription;
import it.wldt.core.engine.LifeCycleListener;
import it.wldt.core.engine.LifeCycleState;
import it.wldt.core.state.DigitalTwinState;

import java.util.Map;

/**
 * @author Marco Picone, Ph.D. - picone.m@gmail.com
 * @project digital-twin-iiot-device
 * @created 21/07/2024 - 21:12
 */
public class LifeCycleMonitor implements LifeCycleListener {

    @Override
    public void onCreate() {
        MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.CREATED);
    }

    @Override
    public void onStart() {
        MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.STARTED);
    }

    @Override
    public void onPhysicalAdapterBound(String s, PhysicalAssetDescription physicalAssetDescription) {

    }

    @Override
    public void onPhysicalAdapterBindingUpdate(String s, PhysicalAssetDescription physicalAssetDescription) {

    }

    @Override
    public void onPhysicalAdapterUnBound(String s, PhysicalAssetDescription physicalAssetDescription, String s1) {

    }

    @Override
    public void onDigitalAdapterBound(String s) {

    }

    @Override
    public void onDigitalAdapterUnBound(String s, String s1) {

    }

    @Override
    public void onDigitalTwinBound(Map<String, PhysicalAssetDescription> map) {
        MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.BOUND);
    }

    @Override
    public void onDigitalTwinUnBound(Map<String, PhysicalAssetDescription> map, String s) {
        MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.UN_BOUND);
    }

    @Override
    public void onSync(DigitalTwinState digitalTwinState) {
        MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.SYNCHRONIZED);
    }

    @Override
    public void onUnSync(DigitalTwinState digitalTwinState) {
        MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.NOT_SYNCHRONIZED);
    }

    @Override
    public void onStop() {
        MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.STOPPED);
    }

    @Override
    public void onDestroy() {
        MetricsManager.getInstance().setDigitalTwinLifeCycleStateValue(LifeCycleState.DESTROYED);
    }
}
