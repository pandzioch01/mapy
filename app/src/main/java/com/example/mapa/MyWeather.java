package com.example.mapa;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONException;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class MyWeather extends AppCompatActivity {
    private static final String EXTRA_LATITUDE = "latitude";
    private static final String EXTRA_LONGITUDE = "longitude";
    private static final String API_KEY = "api_key";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private Future<?> weatherRequest;
    private int requestVersion;
    private SharedPreferences preferences;
    private double latitude;
    private double longitude;
    private View statusPanel;
    private View progress;
    private TextView status;
    private MaterialButton statusAction;
    private View details;

    static Intent forLocation(Context context, Location location) {
        return new Intent(context, MyWeather.class)
                .putExtra(EXTRA_LATITUDE, location.getLatitude())
                .putExtra(EXTRA_LONGITUDE, location.getLongitude());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        latitude = getIntent().getDoubleExtra(EXTRA_LATITUDE, Double.NaN);
        longitude = getIntent().getDoubleExtra(EXTRA_LONGITUDE, Double.NaN);
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)) {
            Toast.makeText(this, R.string.location_unavailable, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_weather);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.weather_screen), (view, insets) -> {
            Insets safeArea = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return insets;
        });
        MaterialToolbar toolbar = findViewById(R.id.weather_toolbar);
        toolbar.setNavigationOnClickListener(view -> finish());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.weather_settings) {
                showKeyDialog();
                return true;
            }
            return false;
        });

        statusPanel = findViewById(R.id.weather_status_panel);
        progress = findViewById(R.id.weather_progress);
        status = findViewById(R.id.weather_status);
        statusAction = findViewById(R.id.weather_status_action);
        details = findViewById(R.id.weather_details);
        TextView source = findViewById(R.id.weather_source);
        source.setMovementMethod(LinkMovementMethod.getInstance());
        preferences = getSharedPreferences("openweather", MODE_PRIVATE);
        loadWeather();
    }

    private void loadWeather() {
        int version = ++requestVersion;
        if (weatherRequest != null) {
            weatherRequest.cancel(true);
        }

        String apiKey = preferences.getString(API_KEY, "");
        if (apiKey.isEmpty()) {
            showStatus(R.string.weather_key_required, R.string.weather_set_key, this::showKeyDialog);
            return;
        }

        showStatus(R.string.weather_loading, 0, null);
        String requestUrl = Uri.parse("https://api.openweathermap.org/data/2.5/weather").buildUpon()
                .appendQueryParameter("lat", Double.toString(latitude))
                .appendQueryParameter("lon", Double.toString(longitude))
                .appendQueryParameter("appid", apiKey)
                .appendQueryParameter("units", "metric")
                .appendQueryParameter("lang", "pl")
                .build().toString();

        weatherRequest = executor.submit(() -> {
            try {
                OpenWeatherData weather = new OpenWeatherData(HttpRequest.executeGet(requestUrl));
                showRequestResult(version, () -> showWeather(weather));
            } catch (HttpRequest.HttpStatusException error) {
                showRequestResult(version, () -> showHttpError(error.status));
            } catch (IOException | JSONException | DateTimeException error) {
                showRequestResult(version, () -> showStatus(
                        R.string.weather_failed, R.string.weather_retry, this::loadWeather));
            }
        });
    }

    private void showRequestResult(int version, Runnable result) {
        runOnUiThread(() -> {
            if (version == requestVersion && !isDestroyed() && !isFinishing()) {
                result.run();
            }
        });
    }

    private void showHttpError(int statusCode) {
        if (statusCode == HttpURLConnection.HTTP_UNAUTHORIZED || statusCode == HttpURLConnection.HTTP_FORBIDDEN) {
            showStatus(R.string.weather_key_rejected, R.string.weather_set_key, this::showKeyDialog);
            return;
        }
        int message = statusCode == 429 ? R.string.weather_limit : R.string.weather_failed;
        showStatus(message, R.string.weather_retry, this::loadWeather);
    }

    private void showStatus(int message, int buttonText, Runnable action) {
        details.setVisibility(View.GONE);
        statusPanel.setVisibility(View.VISIBLE);
        progress.setVisibility(action == null ? View.VISIBLE : View.GONE);
        status.setText(message);
        statusAction.setVisibility(action == null ? View.GONE : View.VISIBLE);
        if (action != null) {
            statusAction.setText(buttonText);
            statusAction.setOnClickListener(view -> action.run());
        }
    }

    private void showKeyDialog() {
        EditText keyInput = new EditText(this);
        keyInput.setHint(R.string.weather_key_hint);
        keyInput.setSingleLine(true);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        keyInput.setSaveEnabled(false);

        FrameLayout inputContainer = new FrameLayout(this);
        int sidePadding = Math.round(24 * getResources().getDisplayMetrics().density);
        inputContainer.setPadding(sidePadding, 0, sidePadding, 0);
        inputContainer.addView(keyInput, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.weather_set_key)
                .setView(inputContainer)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.weather_save_key, null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String key = keyInput.getText().toString().trim();
            if (key.isEmpty()) {
                keyInput.setError(getString(R.string.weather_key_hint));
                return;
            }
            preferences.edit().putString(API_KEY, key).apply();
            dialog.dismiss();
            loadWeather();
        });
    }

    private void showWeather(OpenWeatherData weather) {
        String place = weather.city.isEmpty() ? getString(R.string.weather_current_location) : weather.city;
        if (!weather.city.isEmpty() && !weather.country.isEmpty()) {
            place = getString(R.string.weather_place, weather.city, weather.country);
        }
        DateTimeFormatter time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(getResources().getConfiguration().getLocales().get(0));
        DateTimeFormatter dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(getResources().getConfiguration().getLocales().get(0));

        setWeatherText(R.id.weather_place, place);
        setWeatherText(R.id.weather_updated, getString(R.string.weather_updated_value,
                formatTime(weather.updatedAt, dateTime, weather)));
        setWeatherText(R.id.weather_description, weather.description);
        setWeatherText(R.id.weather_temperature, formatMeasurement(R.string.weather_celsius, weather.temperature));
        setWeatherText(R.id.weather_range, getString(R.string.weather_range_value,
                formatMeasurement(R.string.weather_celsius, weather.minTemperature),
                formatMeasurement(R.string.weather_celsius, weather.maxTemperature)));
        setWeatherText(R.id.weather_sunrise, getString(R.string.weather_sunrise_value,
                formatTime(weather.sunrise, time, weather)));
        setWeatherText(R.id.weather_sunset, getString(R.string.weather_sunset_value,
                formatTime(weather.sunset, time, weather)));
        setWeatherText(R.id.weather_wind, getString(R.string.weather_wind_value,
                formatMeasurement(R.string.weather_meters_per_second, weather.windSpeed)));
        String pressure = weather.pressure < 0 ? getString(R.string.weather_missing)
                : getString(R.string.weather_hectopascals, weather.pressure);
        String humidity = weather.humidity < 0 ? getString(R.string.weather_missing)
                : getString(R.string.weather_percent, weather.humidity);
        setWeatherText(R.id.weather_pressure, getString(R.string.weather_pressure_value, pressure));
        setWeatherText(R.id.weather_humidity, getString(R.string.weather_humidity_value, humidity));
        statusPanel.setVisibility(View.GONE);
        details.setVisibility(View.VISIBLE);
    }

    private String formatTime(long timestamp, DateTimeFormatter format, OpenWeatherData weather) {
        return timestamp > 0 ? format.format(Instant.ofEpochSecond(timestamp).atOffset(weather.localOffset))
                : getString(R.string.weather_missing);
    }

    private String formatMeasurement(int format, double measurement) {
        return Double.isFinite(measurement) ? getString(format, measurement) : getString(R.string.weather_missing);
    }

    private void setWeatherText(int id, String text) {
        TextView view = findViewById(id);
        view.setText(text);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
