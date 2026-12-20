package lk.agritech.connect.weather.internal.client;

/**
 * The weather service did not answer, or its answer cannot be used.
 */
public class WeatherSourceException extends RuntimeException {

	public WeatherSourceException(String message) {
		super(message);
	}

	public WeatherSourceException(String message, Throwable cause) {
		super(message, cause);
	}

}
