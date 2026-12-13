package com.example.mapa;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.navigationrail.NavigationRailView;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.api.IMapController;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity implements LocationListener {

    private SwipeRefreshLayout swipeRefreshLayout;

    private TextView latitude;
    private TextView longitude;
    private TextView archivaldata;
    private TextView text_network;
    private TextView text_gps;
    private TextView bestprovider;

    private MapView map;
    private IMapController mapController;
    private Marker marker;
    private boolean savingMapImage;

    private LocationManager locationManager;
    private Location lastLocation;

    private String provider;

    private final String[] permissions = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
    };

    private final ActivityResultLauncher<String[]> requestMultiplePermissionsLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> {
                        boolean granted = false;

                        for (Map.Entry<String, Boolean> entry : result.entrySet()) {
                            if (Boolean.TRUE.equals(entry.getValue())) {
                                granted = true;
                            }
                        }

                        if (granted && hasLocationPermission()) {
                            startGPS();
                        } else {
                            Toast.makeText(this, "Brak uprawnień do lokalizacji", Toast.LENGTH_LONG).show();
                        }
                    }
            );

    private final ActivityResultLauncher<String> requestStoragePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    saveMapImage();
                } else {
                    Toast.makeText(this, R.string.map_save_permission_denied, Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            Insets safeArea = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return insets;
        });
        setSupportActionBar(findViewById(R.id.toolbar));
        NavigationRailView navigationRail = findViewById(R.id.navigation_rail);
        navigationRail.setOnItemSelectedListener(item -> handleMenuAction(item.getItemId()));

        latitude = findViewById(R.id.latitude);
        longitude = findViewById(R.id.longitude);
        archivaldata = findViewById(R.id.archivaldata);
        text_network = findViewById(R.id.text_network);
        text_gps = findViewById(R.id.text_gps);
        bestprovider = findViewById(R.id.bestprovider);
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        map = findViewById(R.id.map);

        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        Configuration.getInstance().load(
                getApplicationContext(),
                getSharedPreferences("osmdroid", MODE_PRIVATE)
        );

        Configuration.getInstance().setUserAgentValue(getPackageName());

        map.setMultiTouchControls(true);
        map.setBuiltInZoomControls(true);

        XYTileSource cyclOSM = new XYTileSource(
                "CyclOSM",
                0,
                20,
                256,
                ".png",
                new String[]{
                        "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/",
                        "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/",
                        "https://c.tile-cyclosm.openstreetmap.fr/cyclosm/"
                },
                "© OpenStreetMap contributors, CyclOSM"
        );

        map.setTileSource(cyclOSM);

        mapController = map.getController();
        mapController.setZoom(12);

        marker = new Marker(map);
        marker.setTitle("Moja lokalizacja");
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
//        marker.setIcon(getResources().getDrawable(R.drawable.pointer));
        map.getOverlays().add(marker);

        swipeRefreshLayout.setOnRefreshListener(() -> {
            checkStatus();

            if (hasLocationPermission()) {
                startGPS();
            } else {
                requestMultiplePermissionsLauncher.launch(permissions);
            }

            swipeRefreshLayout.setRefreshing(false);
        });

        checkStatus();

        if (hasLocationPermission()) {
            startGPS();
        } else {
            requestMultiplePermissionsLauncher.launch(permissions);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        return handleMenuAction(item.getItemId()) || super.onOptionsItemSelected(item);
    }

    private boolean handleMenuAction(int id) {
        if (id == R.id.menu_sms || id == R.id.menu_share) {
            shareLocation(id == R.id.menu_sms);
            return true;
        }

        if (id == R.id.menu_save_map) {
            requestMapImageSave();
            return true;
        }

        if (id == R.id.menu_weather) {
            if (lastLocation == null) {
                Toast.makeText(this, R.string.location_unavailable, Toast.LENGTH_SHORT).show();
            } else {
                startActivity(MyWeather.forLocation(this, lastLocation));
            }
            return true;
        }

        return false;
    }

    private void shareLocation(boolean asSms) {
        if (lastLocation == null) {
            Toast.makeText(this, R.string.location_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }

        String coordinates = lastLocation.getLongitude() + " " + lastLocation.getLatitude();
        if (asSms) {
            composeLocationSms(coordinates);
            return;
        }

        Intent shareIntent = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, coordinates);
        startActivity(Intent.createChooser(shareIntent, null));
    }

    private void composeLocationSms(String coordinates) {
        Intent smsIntent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"));
        smsIntent.putExtra("sms_body", coordinates);

        try {
            startActivity(smsIntent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.sms_app_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestMapImageSave() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && ActivityCompat.checkSelfPermission(
                this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            return;
        }

        saveMapImage();
    }

    private void saveMapImage() {
        if (savingMapImage) {
            return;
        }

        int width = map.getWidth();
        int height = map.getHeight();
        if (width <= 0 || height <= 0) {
            Toast.makeText(this, R.string.map_save_failed, Toast.LENGTH_SHORT).show();
            return;
        }

        Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        map.draw(new Canvas(image));
        savingMapImage = true;

        Context context = getApplicationContext();
        new Thread(() -> {
            boolean saved = false;
            try {
                MapImageStorage.save(context, image);
                saved = true;
            } catch (IOException | RuntimeException e) {
                Log.e("MapImageStorage", "Unable to save map image", e);
            } finally {
                image.recycle();
            }

            int message = saved ? R.string.map_saved : R.string.map_save_failed;
            runOnUiThread(() -> {
                savingMapImage = false;
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
            });
        }, "save-map-image").start();
    }

    private boolean hasLocationPermission() {
        return ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
                || ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
    }

    private void startGPS() {
        if (!hasLocationPermission()) {
            return;
        }

        try {
            Criteria criteria = new Criteria();
            criteria.setAccuracy(Criteria.ACCURACY_FINE);

            provider = locationManager.getBestProvider(criteria, true);

            if (provider == null) {
                text_gps.setText("gps niedostepny");
                text_gps.setTextColor(Color.RED);

                Toast.makeText(
                        this,
                        "wlacz lokalizacje",
                        Toast.LENGTH_LONG
                ).show();

                return;
            }

            bestprovider.setText(
                    String.format(Locale.getDefault(), "Best provider: %s", provider)
            );

            locationManager.removeUpdates(this);

            locationManager.requestLocationUpdates(
                    provider,
                    1000,
                    1,
                    this
            );

            Location location = locationManager.getLastKnownLocation(provider);

            if (location != null) {
                updateMap(location);
            }

        } catch (SecurityException e) {
            Toast.makeText(this, "Brak dostepu do gps", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateMap(Location location) {
        lastLocation = location;
        double latitudeD = location.getLatitude();
        double longitudeD = location.getLongitude();

        latitude.setText(String.format(Locale.getDefault(), "Latitude: %.6f", latitudeD));
        longitude.setText(String.format(Locale.getDefault(), "Longitude: %.6f", longitudeD));

        String oldData = archivaldata.getText().toString();

        if (oldData.equals("Brak odczytów")) {
            oldData = "";
        }

        String newData = String.format(
                Locale.getDefault(),
                "%.6f   %.6f\n",
                latitudeD,
                longitudeD
        );

        archivaldata.setText(oldData + newData);

        GeoPoint geoPoint = new GeoPoint(latitudeD, longitudeD);

        marker.setPosition(geoPoint);
        mapController.setCenter(geoPoint);
        map.invalidate();

        text_gps.setText("GPS: ON");
        text_gps.setTextColor(Color.GREEN);
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        updateMap(location);

        Toast.makeText(
                this,
                "Location updated",
                Toast.LENGTH_SHORT
        ).show();
    }

    @Override
    public void onProviderEnabled(@NonNull String provider) {
        checkStatus();
    }

    @Override
    public void onProviderDisabled(@NonNull String provider) {
        checkStatus();
    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
    }

    private void checkStatus() {
        boolean gpsEnabled;

        try {
            gpsEnabled = locationManager.isProviderEnabled(
                    LocationManager.GPS_PROVIDER
            );
        } catch (Exception e) {
            gpsEnabled = false;
        }

        if (gpsEnabled) {
            text_gps.setText("GPS: ON");
            text_gps.setTextColor(Color.GREEN);
        } else {
            text_gps.setText("GPS: OFF");
            text_gps.setTextColor(Color.RED);
        }

        ConnectivityManager cm = (ConnectivityManager)
                getSystemService(Context.CONNECTIVITY_SERVICE);

        boolean internet = false;

        if (cm != null) {
            Network network = cm.getActiveNetwork();

            if (network != null) {
                NetworkCapabilities capabilities =
                        cm.getNetworkCapabilities(network);

                internet = capabilities != null
                        && capabilities.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET
                );
            }
        }

        if (internet) {
            text_network.setText("Internet: ON");
            text_network.setTextColor(Color.GREEN);
        } else {
            text_network.setText("Internet: OFF");
            text_network.setTextColor(Color.RED);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        map.onResume();
        checkStatus();

        if (hasLocationPermission()) {
            startGPS();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        map.onPause();

        if (locationManager != null && hasLocationPermission()) {
            locationManager.removeUpdates(this);
        }
    }
}
