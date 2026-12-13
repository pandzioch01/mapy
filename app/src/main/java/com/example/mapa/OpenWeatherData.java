package com.example.mapa;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.ZoneOffset;

final class OpenWeatherData {
    final String city;
    final String country;
    final String description;
    final double temperature;
    final double minTemperature;
    final double maxTemperature;
    final double windSpeed;
    final int pressure;
    final int humidity;
    final long updatedAt;
    final long sunrise;
    final long sunset;
    final ZoneOffset localOffset;

    OpenWeatherData(String response) throws JSONException {
        JSONObject data = new JSONObject(response);
        JSONObject main = data.getJSONObject("main");
        JSONObject system = data.optJSONObject("sys");
        JSONObject wind = data.optJSONObject("wind");
        JSONArray conditions = data.optJSONArray("weather");
        JSONObject condition = conditions == null ? null : conditions.optJSONObject(0);

        city = data.optString("name", "");
        country = system == null ? "" : system.optString("country", "");
        description = condition == null ? "" : condition.optString("description", "");
        temperature = main.getDouble("temp");
        minTemperature = main.optDouble("temp_min");
        maxTemperature = main.optDouble("temp_max");
        windSpeed = wind == null ? Double.NaN : wind.optDouble("speed");
        pressure = main.optInt("pressure", -1);
        humidity = main.optInt("humidity", -1);
        updatedAt = data.optLong("dt", 0);
        sunrise = system == null ? 0 : system.optLong("sunrise", 0);
        sunset = system == null ? 0 : system.optLong("sunset", 0);
        localOffset = ZoneOffset.ofTotalSeconds(data.optInt("timezone", 0));
    }
}
