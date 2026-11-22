package com.mpteam4.seoulrecyclingguide;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.location.LocationManagerCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.mpteam4.seoulrecyclingguide.data.RegionRepository;
import com.mpteam4.seoulrecyclingguide.model.RegionArea;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 현 위치로 자치구를 추정하고 관리구역 후보를 보여준다. 선택 확정 전에는 저장하지 않는다. */
public class RegionLocationActivity extends Activity {
    private static final String TAG = "RegionLocationActivity";
    private static final int LOCATION_PERMISSION_REQUEST = 301;
    private static final long LOCATION_TIMEOUT_MS = 12_000L;
    private static final long GEOCODE_TIMEOUT_MS = 12_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService geocodeExecutor = Executors.newSingleThreadExecutor();
    private TextView statusText;
    private ProgressBar progress;
    private LinearLayout candidateList;
    private CancellationSignal locationSignal;
    private Runnable timeout;
    private int generation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_region_location);
        applySystemBarInsets(findViewById(R.id.regionLocationRoot));

        statusText = findViewById(R.id.textLocationStatus);
        progress = findViewById(R.id.progressLocation);
        candidateList = findViewById(R.id.locationCandidateList);
        findViewById(R.id.buttonLocationBack).setOnClickListener(view -> finish());
        findViewById(R.id.buttonLocationRetry).setOnClickListener(view -> beginLookup());
        findViewById(R.id.buttonLocationManual).setOnClickListener(view -> chooseManually());
        beginLookup();
    }

    private void beginLookup() {
        cancelActiveLookup();
        int token = ++generation;
        candidateList.removeAllViews();
        showBusy(R.string.region_location_loading);
        if (hasLocationPermission()) {
            requestCurrentLocation(token);
        } else {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_PERMISSION_REQUEST);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != LOCATION_PERMISSION_REQUEST) {
            return;
        }
        int token = generation;
        if (hasLocationPermission()) {
            requestCurrentLocation(token);
        } else {
            showError(token, R.string.region_location_permission_denied);
        }
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasPreciseLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestCurrentLocation(int token) {
        if (!isActive(token)) {
            return;
        }
        LocationManager manager = getSystemService(LocationManager.class);
        if (manager == null) {
            showError(token, R.string.region_location_unavailable);
            return;
        }
        try {
            boolean gpsAvailable = hasPreciseLocation()
                    && manager.isProviderEnabled(LocationManager.GPS_PROVIDER);
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                requestFromProvider(token, manager, LocationManager.NETWORK_PROVIDER,
                        gpsAvailable);
            } else if (gpsAvailable) {
                requestFromProvider(token, manager, LocationManager.GPS_PROVIDER, false);
            } else {
                showError(token, R.string.region_location_disabled);
            }
        } catch (SecurityException | IllegalArgumentException error) {
            Log.w(TAG, "Location provider unavailable", error);
            showError(token, R.string.region_location_unavailable);
        }
    }

    private void requestFromProvider(int token, LocationManager manager, String provider,
                                     boolean tryGpsNext) {
        if (!isActive(token)) {
            return;
        }
        cancelLocationRequest();
        CancellationSignal signal = new CancellationSignal();
        locationSignal = signal;
        scheduleTimeout(token, LOCATION_TIMEOUT_MS, () -> {
            if (locationSignal != signal) {
                return;
            }
            if (tryGpsNext) {
                requestFromProvider(token, manager, LocationManager.GPS_PROVIDER, false);
            } else {
                showError(token, R.string.region_location_unavailable);
            }
        });
        try {
            LocationManagerCompat.getCurrentLocation(manager, provider, signal,
                    ContextCompat.getMainExecutor(this), location -> {
                        if (!isActive(token) || locationSignal != signal) {
                            return;
                        }
                        cancelLocationRequest();
                        if (location != null) {
                            reverseGeocode(token, location);
                        } else if (tryGpsNext) {
                            requestFromProvider(token, manager,
                                    LocationManager.GPS_PROVIDER, false);
                        } else {
                            showError(token, R.string.region_location_unavailable);
                        }
                    });
        } catch (SecurityException | IllegalArgumentException error) {
            Log.w(TAG, "Could not request current location", error);
            showError(token, R.string.region_location_unavailable);
        }
    }

    private void reverseGeocode(int token, Location location) {
        if (!Geocoder.isPresent()) {
            showError(token, R.string.region_location_geocode_error);
            return;
        }
        showBusy(R.string.region_location_geocoding);
        scheduleTimeout(token, GEOCODE_TIMEOUT_MS,
                () -> showError(token, R.string.region_location_geocode_error));
        Geocoder geocoder = new Geocoder(this, Locale.KOREAN);
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 3,
                        new Geocoder.GeocodeListener() {
                            @Override
                            public void onGeocode(List<Address> addresses) {
                                runOnUiThread(() -> showCandidates(token, addresses));
                            }

                            @Override
                            public void onError(String errorMessage) {
                                runOnUiThread(() -> showError(token,
                                        R.string.region_location_geocode_error));
                            }
                        });
            } catch (RuntimeException error) {
                Log.w(TAG, "Could not reverse geocode", error);
                showError(token, R.string.region_location_geocode_error);
            }
        } else {
            geocodeExecutor.execute(() -> {
                try {
                    List<Address> addresses = geocoder.getFromLocation(
                            location.getLatitude(), location.getLongitude(), 3);
                    runOnUiThread(() -> showCandidates(token, addresses));
                } catch (IOException | RuntimeException error) {
                    Log.w(TAG, "Could not reverse geocode", error);
                    runOnUiThread(() -> showError(token,
                            R.string.region_location_geocode_error));
                }
            });
        }
    }

    private void showCandidates(int token, List<Address> addresses) {
        if (!isActive(token)) {
            return;
        }
        if (addresses == null || addresses.isEmpty()) {
            showError(token, R.string.region_location_geocode_error);
            return;
        }
        String district = null;
        String dong = "";
        boolean inSeoul = false;
        List<RegionArea> areas;
        try (RegionRepository repository = new RegionRepository(this)) {
            List<String> districts = repository.districts();
            for (Address address : addresses) {
                String addressLine = address.getMaxAddressLineIndex() >= 0
                        ? address.getAddressLine(0) : "";
                inSeoul |= RegionLocationMatcher.isSeoul(address.getAdminArea(),
                        address.getLocality(), addressLine);
                district = RegionLocationMatcher.district(districts,
                        address.getAdminArea(), address.getSubAdminArea(),
                        address.getLocality(), addressLine);
                if (district != null) {
                    dong = address.getSubLocality() == null
                            ? "" : address.getSubLocality().trim();
                    break;
                }
            }
            if (district == null) {
                showError(token, inSeoul ? R.string.region_location_district_missing
                        : R.string.region_location_outside);
                return;
            }
            areas = repository.areas(district);
        } catch (RuntimeException error) {
            Log.e(TAG, "Could not read regional areas", error);
            showError(token, R.string.region_data_error);
            return;
        }
        if (areas.isEmpty()) {
            showError(token, getString(R.string.region_location_no_data, district));
            return;
        }

        clearTimeout();
        generation++;
        progress.setVisibility(View.GONE);
        String dongLabel = dong.isEmpty() ? "" : getString(R.string.region_location_dong, dong);
        statusText.setText(getString(R.string.region_location_candidates,
                district, dongLabel, areas.size()));
        for (RegionArea area : RegionLocationMatcher.rankedAreas(areas, dong)) {
            addCandidate(area, RegionLocationMatcher.matchesDong(area, dong));
        }
    }

    private void addCandidate(RegionArea area, boolean matchedDong) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setMinimumHeight(dp(64));
        card.setBackgroundResource(R.drawable.home_card);
        card.setClickable(true);
        card.setFocusable(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(10);
        card.setLayoutParams(params);

        TextView label = new TextView(this);
        label.setText(RegionSelection.displayLabel(area));
        label.setTextColor(0xFF183F2C);
        label.setTextSize(15);
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(label);
        if (matchedDong) {
            TextView hint = new TextView(this);
            hint.setText(R.string.region_location_match);
            hint.setTextColor(0xFF17653E);
            hint.setTextSize(12);
            hint.setPadding(0, dp(5), 0, 0);
            card.addView(hint);
        }
        card.setOnClickListener(view -> confirmArea(area));
        candidateList.addView(card);
    }

    private void confirmArea(RegionArea area) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.region_location_confirm_title)
                .setMessage(getString(R.string.region_location_confirm_body,
                        area.district, RegionSelection.displayLabel(area)))
                .setPositiveButton(R.string.region_location_use, (dialog, which) -> {
                    RegionSelection.save(this, area);
                    setResult(RESULT_OK);
                    finish();
                })
                .setNegativeButton(R.string.region_cancel, null)
                .show();
    }

    private void chooseManually() {
        generation++;
        cancelActiveLookup();
        progress.setVisibility(View.GONE);
        statusText.setText(R.string.region_location_manual_hint);
        RegionSelection.chooseManual(this, area -> {
            RegionSelection.save(this, area);
            setResult(RESULT_OK);
            finish();
        });
    }

    private void showBusy(int message) {
        statusText.setText(message);
        progress.setVisibility(View.VISIBLE);
    }

    private void showError(int token, int message) {
        showError(token, getString(message));
    }

    private void showError(int token, String message) {
        if (!isActive(token)) {
            return;
        }
        generation++;
        cancelActiveLookup();
        progress.setVisibility(View.GONE);
        statusText.setText(message);
        candidateList.removeAllViews();
    }

    private boolean isActive(int token) {
        return generation == token && !isFinishing() && !isDestroyed();
    }

    private void scheduleTimeout(int token, long delayMillis, Runnable action) {
        clearTimeout();
        timeout = () -> {
            if (isActive(token)) {
                action.run();
            }
        };
        handler.postDelayed(timeout, delayMillis);
    }

    private void clearTimeout() {
        if (timeout != null) {
            handler.removeCallbacks(timeout);
            timeout = null;
        }
    }

    private void cancelLocationRequest() {
        if (locationSignal != null) {
            locationSignal.cancel();
            locationSignal = null;
        }
    }

    private void cancelActiveLookup() {
        clearTimeout();
        cancelLocationRequest();
    }

    @Override
    protected void onDestroy() {
        generation++;
        cancelActiveLookup();
        geocodeExecutor.shutdownNow();
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void applySystemBarInsets(View root) {
        final int left = root.getPaddingLeft();
        final int top = root.getPaddingTop();
        final int right = root.getPaddingRight();
        final int bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(left + bars.left, top + bars.top,
                    right + bars.right, bottom + bars.bottom);
            return insets;
        });
        root.post(() -> ViewCompat.requestApplyInsets(root));
    }
}
