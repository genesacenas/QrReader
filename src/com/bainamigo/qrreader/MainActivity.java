package com.bainamigo.qrreader;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Vibrator;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Locale;

/**
 * QR Reader: an independent reader that can launch or
 * execute what a code carries. The camera and decode
 * posture is Bain Camera's proven scanner house
 * (Camera2 + ZXing core) transplanted whole. On a
 * decode the payload is classified - link, APK
 * download, phone, email, message, location, Wi-Fi,
 * or plain text - and the LAUNCH button hands it to
 * the system to act on. Wi-Fi codes show their
 * credentials and copy the password; joining a
 * network stays with the system's own settings.
 */
public class MainActivity extends Activity {

    private TextureView textureView;
    private android.widget.ImageView pickedView;
    private TextView kindText;
    private TextView resultText;
    private Button launchBtn;
    private String lastResult = "";
    private long lastScanTime = 0;

    private CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private ImageReader imageReader;
    private HandlerThread bgThread;
    private Handler bgHandler;
    private final MultiFormatReader reader = new MultiFormatReader();
    private volatile boolean scanning = true;
    private boolean permGranted = false;
    private boolean cameraOpening = false;

    private static final int TEAL = 0xFF00695C;
    private static final int INK = 0xFF212121;
    private static final int SUB = 0xFF616161;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFFFFFFF);

        android.widget.FrameLayout stage =
                new android.widget.FrameLayout(this);
        textureView = new TextureView(this);
        stage.addView(textureView,
                new android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams
                                .MATCH_PARENT));
        pickedView = new android.widget.ImageView(this);
        pickedView.setScaleType(
                android.widget.ImageView.ScaleType.FIT_CENTER);
        pickedView.setBackgroundColor(0xFF000000);
        pickedView.setVisibility(View.GONE);
        stage.addView(pickedView,
                new android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams
                                .MATCH_PARENT));
        root.addView(stage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        kindText = new TextView(this);
        kindText.setText("Point at a QR code or barcode");
        kindText.setTextColor(TEAL);
        kindText.setTextSize(15);
        kindText.setTypeface(null, android.graphics.Typeface.BOLD);
        kindText.setPadding(32, 24, 32, 0);
        root.addView(kindText);

        resultText = new TextView(this);
        resultText.setText("What it carries will stand here, "
                + "ready to launch.");
        resultText.setTextColor(INK);
        resultText.setTextSize(14);
        resultText.setPadding(32, 8, 32, 16);
        root.addView(resultText);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(24, 0, 24, 8);

        launchBtn = new Button(this);
        launchBtn.setText("LAUNCH");
        launchBtn.setOnClickListener(v -> launch());
        btnRow.addView(launchBtn, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button copyBtn = new Button(this);
        copyBtn.setText("COPY");
        copyBtn.setOnClickListener(v -> {
            if (lastResult.isEmpty()) {
                Toast.makeText(this, "Nothing scanned yet",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("scan", lastResult));
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        });
        btnRow.addView(copyBtn, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button rescanBtn = new Button(this);
        rescanBtn.setText("RESCAN");
        rescanBtn.setOnClickListener(v -> {
            pickedView.setVisibility(View.GONE);
            lastResult = "";
            kindText.setText("Point at a QR code or barcode");
            resultText.setText("What it carries will stand here, "
                    + "ready to launch.");
            launchBtn.setText("LAUNCH");
        });
        btnRow.addView(rescanBtn, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(btnRow);

        LinearLayout fileRow = new LinearLayout(this);
        fileRow.setOrientation(LinearLayout.HORIZONTAL);
        fileRow.setPadding(24, 0, 24, 8);
        Button fileBtn = new Button(this);
        fileBtn.setText("PICK IMAGE FILE");
        fileBtn.setOnClickListener(v -> {
            Intent pick = new Intent(
                    Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            startActivityForResult(pick, 7);
        });
        fileRow.addView(fileBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(fileRow);

        TextView footer = new TextView(this);
        footer.setText("Developed by Bain Amigo");
        footer.setTextColor(SUB);
        footer.setTextSize(11);
        footer.setGravity(android.view.Gravity.CENTER);
        footer.setPadding(0, 4, 0, 16);
        root.addView(footer);

        setContentView(root);

        permGranted = checkSelfPermission(
                android.Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
        if (!permGranted) {
            requestPermissions(new String[]{
                    android.Manifest.permission.CAMERA}, 1);
        }

        textureView.setSurfaceTextureListener(
                new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(
                    android.graphics.SurfaceTexture st, int w, int h) {
                if (permGranted) openCamera();
            }
            @Override public void onSurfaceTextureSizeChanged(
                    android.graphics.SurfaceTexture st, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(
                    android.graphics.SurfaceTexture st) { return true; }
            @Override public void onSurfaceTextureUpdated(
                    android.graphics.SurfaceTexture st) {}
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions,
                grantResults);
        if (requestCode == 1) {
            permGranted = grantResults.length > 0
                    && grantResults[0]
                            == PackageManager.PERMISSION_GRANTED;
            if (permGranted) {
                if (textureView.isAvailable()) openCamera();
            } else {
                kindText.setText("Camera permission needed");
                resultText.setText("A reader needs eyes. Grant the "
                        + "camera permission and reopen QR Reader.");
            }
        }
    }

    // ----- The file road: decode a code out of an
    // image the user picks - a screenshot, a photo,
    // a saved QR. No camera involved. -----

    @Override
    protected void onActivityResult(int requestCode,
            int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != 7 || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        new Thread(() -> {
            String found = null;
            android.graphics.Bitmap shownBmp = null;
            try {
                java.io.InputStream boundsIn =
                        getContentResolver().openInputStream(uri);
                android.graphics.BitmapFactory.Options bounds =
                        new android.graphics.BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                android.graphics.BitmapFactory.decodeStream(
                        boundsIn, null, bounds);
                if (boundsIn != null) boundsIn.close();
                int sample = 1;
                int longest = Math.max(bounds.outWidth,
                        bounds.outHeight);
                while (longest / sample > 2048) sample *= 2;
                java.io.InputStream in =
                        getContentResolver().openInputStream(uri);
                android.graphics.BitmapFactory.Options opts =
                        new android.graphics.BitmapFactory.Options();
                opts.inSampleSize = sample;
                android.graphics.Bitmap bmp =
                        android.graphics.BitmapFactory.decodeStream(
                                in, null, opts);
                if (in != null) in.close();
                if (bmp != null) {
                    shownBmp = bmp;
                    int w = bmp.getWidth();
                    int h = bmp.getHeight();
                    int[] pixels = new int[w * h];
                    bmp.getPixels(pixels, 0, w, 0, 0, w, h);
                    RGBLuminanceSource source =
                            new RGBLuminanceSource(w, h, pixels);
                    BinaryBitmap bitmap = new BinaryBitmap(
                            new HybridBinarizer(source));
                    Result result = new MultiFormatReader().decode(bitmap);
                    if (result != null) found = result.getText();
                }
            } catch (Exception ignored) {
            }
            final String text = found;
            final android.graphics.Bitmap toShow = shownBmp;
            runOnUiThread(() -> {
                if (toShow != null) {
                    pickedView.setImageBitmap(toShow);
                    pickedView.setVisibility(View.VISIBLE);
                }
                if (text != null) {
                    lastResult = text;
                    onDecoded(text);
                } else {
                    kindText.setText("No code found");
                    resultText.setText("That image carries no "
                            + "readable QR code or barcode. "
                            + "Try a sharper or closer image.");
                    launchBtn.setText("LAUNCH");
                    Toast.makeText(this, "No code in that image",
                            Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    // ----- Classification: what the payload is -----

    private String classify(String s) {
        String low = s.toLowerCase(Locale.US);
        if (low.startsWith("wifi:")) return "Wi-Fi network";
        if (low.startsWith("tel:")) return "Phone number";
        if (low.startsWith("mailto:")) return "Email";
        if (low.startsWith("sms:") || low.startsWith("smsto:"))
            return "Text message";
        if (low.startsWith("geo:")) return "Location";
        if (low.startsWith("otpauth:")) return "Authenticator code";
        if (low.startsWith("http://") || low.startsWith("https://")) {
            return low.split("\\?")[0].endsWith(".apk")
                    ? "APK download" : "Link";
        }
        if (!s.contains(" ") && s.contains(".")
                && !s.contains(":")) return "Link";
        return "Text";
    }

    private String launchLabel(String kind) {
        switch (kind) {
            case "Link": return "OPEN LINK";
            case "APK download": return "DOWNLOAD APK";
            case "Phone number": return "CALL";
            case "Email": return "WRITE EMAIL";
            case "Text message": return "SEND TEXT";
            case "Location": return "OPEN MAP";
            case "Wi-Fi network": return "COPY PASSWORD";
            case "Authenticator code": return "OPEN CODE";
            default: return "LAUNCH";
        }
    }

    // ----- Launch: hand the payload to the system -----

    private void launch() {
        if (lastResult.isEmpty()) {
            Toast.makeText(this, "Nothing scanned yet",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String kind = classify(lastResult);
        if ("Text".equals(kind)) {
            Toast.makeText(this,
                    "Just text - COPY is its road",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if ("Wi-Fi network".equals(kind)) {
            String pw = wifiField(lastResult, "P:");
            if (pw.isEmpty()) {
                Toast.makeText(this, "This Wi-Fi code carries "
                        + "no password", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("wifi", pw));
            Toast.makeText(this, "Password copied - join \""
                    + wifiField(lastResult, "S:")
                    + "\" from Wi-Fi settings",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String url = lastResult;
        String low = url.toLowerCase(Locale.US);
        if ("Link".equals(kind) || "APK download".equals(kind)) {
            if (!low.startsWith("http://")
                    && !low.startsWith("https://")) {
                url = "https://" + url;
            }
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "No app can take that",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private String wifiField(String s, String key) {
        int i = s.indexOf(key);
        if (i < 0) return "";
        int j = s.indexOf(';', i);
        return j < 0 ? s.substring(i + key.length())
                : s.substring(i + key.length(), j);
    }

    private void onDecoded(String text) {
        String kind = classify(text);
        kindText.setText(kind);
        if ("Wi-Fi network".equals(kind)) {
            resultText.setText("Network: "
                    + wifiField(text, "S:")
                    + "\nSecurity: " + wifiField(text, "T:")
                    + "\nPassword: " + wifiField(text, "P:"));
        } else {
            resultText.setText(text);
        }
        launchBtn.setText(launchLabel(kind));
        try {
            Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vib != null) vib.vibrate(60);
        } catch (Exception ignored) { }
    }

    // ----- Camera house (transplanted from Bain Camera) -----

    @Override
    protected void onResume() {
        super.onResume();
        startBg();
        scanning = true;
        if (textureView.isAvailable() && permGranted) openCamera();
    }

    @Override
    protected void onPause() {
        scanning = false;
        closeCamera();
        stopBg();
        super.onPause();
    }

    private void startBg() {
        bgThread = new HandlerThread("qr-bg");
        bgThread.start();
        bgHandler = new Handler(bgThread.getLooper());
    }

    private void stopBg() {
        if (bgThread != null) {
            bgThread.quitSafely();
            try { bgThread.join(); } catch (InterruptedException ignored) {}
            bgThread = null;
            bgHandler = null;
        }
    }

    private void openCamera() {
        if (cameraDevice != null || cameraOpening) return;
        cameraOpening = true;
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            String camId = cm.getCameraIdList()[0]; // back camera
            CameraCharacteristics chars = cm.getCameraCharacteristics(camId);
            StreamConfigurationMap map = chars.get(
                    CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size[] sizes = map.getOutputSizes(ImageFormat.YUV_420_888);
            Size chosen = sizes[0];
            for (Size s : sizes) {
                if (s.getWidth() == 1280 && s.getHeight() == 720) {
                    chosen = s;
                    break;
                }
            }
            final Size previewSize = chosen;
            imageReader = ImageReader.newInstance(
                    previewSize.getWidth(), previewSize.getHeight(),
                    ImageFormat.YUV_420_888, 2);
            imageReader.setOnImageAvailableListener(
                    new ImageReader.OnImageAvailableListener() {
                        @Override
                        public void onImageAvailable(ImageReader r) {
                            Image img = null;
                            try {
                                img = r.acquireLatestImage();
                                if (img != null && scanning) decodeImage(img);
                            } catch (Throwable ignored) {
                            } finally {
                                if (img != null) img.close();
                            }
                        }
                    }, bgHandler);
            if (checkSelfPermission(android.Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            cm.openCamera(camId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice d) {
                    cameraOpening = false;
                    cameraDevice = d;
                    try {
                        Surface previewSurface = new Surface(
                                textureView.getSurfaceTexture());
                        textureView.getSurfaceTexture().setDefaultBufferSize(
                                previewSize.getWidth(), previewSize.getHeight());
                        final CaptureRequest.Builder builder = d.createCaptureRequest(
                                CameraDevice.TEMPLATE_PREVIEW);
                        builder.addTarget(previewSurface);
                        builder.addTarget(imageReader.getSurface());
                        d.createCaptureSession(
                                Arrays.asList(previewSurface,
                                        imageReader.getSurface()),
                                new CameraCaptureSession.StateCallback() {
                                    @Override
                                    public void onConfigured(
                                            CameraCaptureSession s) {
                                        captureSession = s;
                                        try {
                                            s.setRepeatingRequest(
                                                    builder.build(), null, bgHandler);
                                        } catch (CameraAccessException ignored) {}
                                    }
                                    @Override
                                    public void onConfigureFailed(
                                            CameraCaptureSession s) {}
                                }, bgHandler);
                    } catch (CameraAccessException ignored) {}
                }
                @Override public void onDisconnected(CameraDevice d) {
                    cameraOpening = false;
                    d.close();
                    cameraDevice = null;
                }
                @Override public void onError(CameraDevice d, int e) {
                    cameraOpening = false;
                    d.close();
                    cameraDevice = null;
                }
            }, bgHandler);
        } catch (Exception e) {
            cameraOpening = false;
            Toast.makeText(this, "Camera error: " + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void closeCamera() {
        cameraOpening = false;
        if (captureSession != null) {
            captureSession.close();
            captureSession = null;
        }
        if (cameraDevice != null) {
            cameraDevice.close();
            cameraDevice = null;
        }
        if (imageReader != null) {
            imageReader.close();
            imageReader = null;
        }
    }

    private void decodeImage(Image img) {
        // Throttle to ~5 fps
        long now = System.currentTimeMillis();
        if (now - lastScanTime < 200) return;
        lastScanTime = now;

        try {
            Image.Plane[] planes = img.getPlanes();
            ByteBuffer yBuf = planes[0].getBuffer();
            int w = img.getWidth();
            int h = img.getHeight();
            int yRowStride = planes[0].getRowStride();
            byte[] yData;
            if (yRowStride == w) {
                yData = new byte[yBuf.remaining()];
                yBuf.get(yData);
            } else {
                // Copy row by row to handle stride
                yData = new byte[w * h];
                byte[] row = new byte[yRowStride];
                for (int r = 0; r < h; r++) {
                    yBuf.get(row, 0, yRowStride);
                    System.arraycopy(row, 0, yData, r * w, w);
                }
            }
            PlanarYUVLuminanceSource source = new PlanarYUVLuminanceSource(
                    yData, w, h, 0, 0, w, h, false);
            BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
            final Result result = reader.decodeWithState(bitmap);
            reader.reset();
            if (result != null) {
                final String text = result.getText();
                if (!text.equals(lastResult)) {
                    lastResult = text;
                    runOnUiThread(() -> {
                        pickedView.setVisibility(View.GONE);
                        onDecoded(text);
                    });
                }
            }
        } catch (com.google.zxing.NotFoundException ignored) {
            // No code in frame — normal
        } catch (Exception ignored) {
        } finally {
            reader.reset();
        }
    }
}
