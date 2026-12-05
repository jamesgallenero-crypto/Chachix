package com.example.chachix;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.mlkit.vision.MlKitAnalyzer;
import androidx.camera.view.CameraController;
import androidx.camera.view.LifecycleCameraController;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.Collections;
import java.util.concurrent.Executor;

/**
 * Test-only camera scanner for the Chachix school demo. No real PAN, expiry,
 * CVV, photograph, or recognized OCR text leaves this Activity.
 * Only a boolean test-card-confirmed flag is passed to checkout.
 */
public final class ChachixDemoCardScannerActivity extends AppCompatActivity {
    public static final String EXTRA_DEMO_SCANNED = "chachix_printed_demo_card_confirmed";

    private LifecycleCameraController controller;
    private TextRecognizer recognizer;
    private PreviewView cameraPreview;
    private TextView statusView;
    private TextView matchView;
    private Button useButton;
    private boolean closing;
    private int recognizedFrames;
    private boolean testCardFound;

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    allowed -> {
                        if (allowed) {
                            beginCamera();
                        } else if (statusView != null) {
                            statusView.setText("Camera permission denied. Enable access "
                                    + "in Android settings to scan the printed demo card.");
                        }
                    }
            );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        buildContent();
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            beginCamera();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void buildContent() {
        int rose = Color.rgb(155, 55, 96);
        int plum = Color.rgb(70, 40, 56);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(255, 250, 247));
        int padding = dp(16);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding + bars.left, padding + bars.top,
                    padding + bars.right, padding + bars.bottom);
            return insets;
        });

        TextView title = new TextView(this);
        title.setText("Scan a printed test card");
        title.setTextColor(plum);
        title.setTextSize(23f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, dp(8), 0, dp(5));
        root.addView(title);

        TextView notice = new TextView(this);
        notice.setText("SCHOOL DEMO ONLY. Do not scan real debit or credit cards. "
                + "Point the camera at the printed Chachix test Visa: "
                + "4242 4242 4242 4242.");
        notice.setTextColor(rose);
        notice.setTextSize(13f);
        notice.setPadding(0, dp(6), 0, dp(10));
        root.addView(notice);

        statusView = new TextView(this);
        statusView.setText("Camera starting... Keep the printed test number in focus.");
        statusView.setTextSize(14f);
        statusView.setTextColor(plum);
        statusView.setPadding(0, dp(6), 0, dp(8));
        root.addView(statusView);

        cameraPreview = new PreviewView(this);
        cameraPreview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        cameraPreview.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams cameraParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(cameraPreview, cameraParams);

        matchView = new TextView(this);
        matchView.setText("Waiting for printed test card...");
        matchView.setTextColor(plum);
        matchView.setTextSize(16f);
        matchView.setPadding(0, dp(12), 0, dp(12));
        root.addView(matchView);

        useButton = new Button(this);
        useButton.setText("USE SCANNED TEST CARD");
        useButton.setAllCaps(false);
        useButton.setMinHeight(dp(52));
        useButton.setEnabled(false);
        useButton.setOnClickListener(v -> {
            if (closing || !testCardFound) return;
            closing = true;
            Intent result = new Intent();
            result.putExtra(EXTRA_DEMO_SCANNED, true); // Boolean only. No PAN.
            setResult(RESULT_OK, result);
            finish();
        });
        root.addView(useButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));

        Button cancel = new Button(this);
        cancel.setText("Cancel");
        cancel.setAllCaps(false);
        cancel.setOnClickListener(v -> finish());
        root.addView(cancel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50)));

        setContentView(root);
        ViewCompat.requestApplyInsets(root);
    }

    private void beginCamera() {
        if (closing || controller != null) return;
        Executor mainExecutor = ContextCompat.getMainExecutor(this);
        controller = new LifecycleCameraController(this);
        LifecycleCameraController active = controller;
        try {
            active.setCameraSelector(CameraSelector.DEFAULT_BACK_CAMERA);
            active.setEnabledUseCases(CameraController.IMAGE_ANALYSIS);
            active.setImageAnalysisBackpressureStrategy(
                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST);

            MlKitAnalyzer analyzer = new MlKitAnalyzer(
                    Collections.singletonList(recognizer),
                    ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL,
                    mainExecutor,
                    result -> {
                        if (closing || isFinishing() || isDestroyed() || testCardFound) return;
                        if (result.getThrowable(recognizer) != null) {
                            statusView.setText("Camera is adjusting. Hold the sample steady.");
                            recognizedFrames = 0;
                            return;
                        }
                        Text text = result.getValue(recognizer);
                        // Never display, log, persist, or return OCR text or real PANs.
                        boolean recognized = text != null
                                && ChachixTestVisaGuard.isPrintedDemoVisa(text.getText());
                        if (recognized) {
                            recognizedFrames++;
                            if (recognizedFrames >= 2) {
                                testCardFound = true;
                                matchView.setText("TEST VISA identified: **** 4242");
                                statusView.setText("School demonstration only. No payment will be charged.");
                                useButton.setEnabled(true);
                                active.clearImageAnalysisAnalyzer();
                            } else {
                                statusView.setText("Test card detected. Hold steady...");
                            }
                        } else {
                            recognizedFrames = 0;
                        }
                    }
            );
            active.setImageAnalysisAnalyzer(mainExecutor, analyzer);
            cameraPreview.setController(active);
            active.bindToLifecycle(this);
            active.getInitializationFuture().addListener(() -> {
                if (closing || isFinishing() || isDestroyed()) return;
                try {
                    active.getInitializationFuture().get();
                    if (!testCardFound) {
                        statusView.setText("Align the printed test card with the camera.");
                    }
                } catch (Exception e) {
                    statusView.setText("Camera unavailable. Try restarting the demo scanner.");
                }
            }, mainExecutor);
        } catch (Exception e) {
            statusView.setText("Camera unavailable. Check camera access or use a phone with a camera.");
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        closing = true;
        if (controller != null) {
            controller.clearImageAnalysisAnalyzer();
            controller.unbind();
        }
        if (recognizer != null) recognizer.close();
        super.onDestroy();
    }
}
