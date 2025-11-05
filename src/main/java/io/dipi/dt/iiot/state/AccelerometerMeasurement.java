package io.dipi.dt.iiot.state;

/**
 * @author Marco Picone, Ph.D. - picone.m@gmail.com
 * @project digital-twin-iiot-device
 * @created 21/07/2024 - 09:12
 */
public class AccelerometerMeasurement {

    private long timestamp;

    private double x;

    private double y;

    private double z;

    public AccelerometerMeasurement() {
    }

    public AccelerometerMeasurement(long timestamp, double x, double y, double z) {
        this.timestamp = timestamp;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public double getX() {
        return x;
    }

    public void setX(long x) {
        this.x = x;
    }

    public double getY() {
        return y;
    }

    public void setY(long y) {
        this.y = y;
    }

    public double getZ() {
        return z;
    }

    public void setZ(long z) {
        this.z = z;
    }

    @Override
    public String toString() {
        final StringBuffer sb = new StringBuffer("AccelerometerMeasurement{");
        sb.append("timestamp=").append(timestamp);
        sb.append(", x=").append(x);
        sb.append(", y=").append(y);
        sb.append(", z=").append(z);
        sb.append('}');
        return sb.toString();
    }
}
