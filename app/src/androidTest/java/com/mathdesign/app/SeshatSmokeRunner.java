package com.mathdesign.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

/** Device smoke test for model extraction, JNI loading, and repeated recognition. */
public final class SeshatSmokeRunner extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        runTest("recognizesUpstreamExample", 1, this::recognizeInk);
        runTest("loadsAndCropsPhoto", 2, this::checkPhoto);
        runTest("recognizesBundledFormula", 3, this::recognizePhoto);
        Bundle result = new Bundle();
        result.putString("stream", "MathDesign smoke tests finished.");
        finish(Activity.RESULT_OK, result);
    }

    private interface Test { void run() throws Exception; }

    private void runTest(String name, int current, Test test) {
        Bundle status = new Bundle();
        status.putString("class", getClass().getName());
        status.putString("test", name);
        status.putInt("numtests", 3);
        status.putInt("current", current);
        sendStatus(1, status);
        try {
            test.run();
            sendStatus(0, status);
        } catch (Throwable error) {
            status.putString("stack", android.util.Log.getStackTraceString(error));
            sendStatus(-2, status);
        }
    }

    private void recognizeInk() throws Exception {
        try (InputStream input = getContext().getAssets().open("seshat-example.scgink");
             Scanner scanner = new Scanner(input, "UTF-8").useLocale(Locale.US)) {
            if (!"SCG_INK".equals(scanner.next())) throw new AssertionError("Invalid fixture");
            int count = scanner.nextInt();
            List<List<float[]>> strokes = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int points = scanner.nextInt();
                List<float[]> stroke = new ArrayList<>();
                for (int j = 0; j < points; j++) {
                    stroke.add(new float[] {scanner.nextFloat(), scanner.nextFloat()});
                }
                strokes.add(stroke);
            }
            for (int i = 0; i < 2; i++) {
                String latex = SeshatRecognizer.INSTANCE.recognize(getTargetContext(), strokes);
                if (latex.trim().isEmpty()) throw new AssertionError("Empty recognition result");
            }
        }
    }

    private void checkPhoto() throws Exception {
        Bitmap image = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888);
        image.eraseColor(0xffffffff);
        Uri uri = CaptureProvider.Companion.create(getTargetContext());
        try {
            try (OutputStream out = getTargetContext().getContentResolver().openOutputStream(uri)) {
                if (out == null || !image.compress(Bitmap.CompressFormat.JPEG, 90, out))
                    throw new AssertionError("Capture write failed");
            }
            Bitmap loaded = PhotoImages.INSTANCE.load(getTargetContext(), uri);
            Bitmap cropped = PhotoImages.INSTANCE.crop(loaded, new RectF(0, 0, .5f, .5f));
            if (cropped.getWidth() != 20 || cropped.getHeight() != 10)
                throw new AssertionError("Unexpected crop dimensions");
        } finally {
            CaptureProvider.Companion.file(getTargetContext(), uri).delete();
        }
    }

    private void recognizePhoto() throws Exception {
        for (String fixture : new String[] {"2.png", "5.png"}) {
            try (InputStream input = getContext().getAssets().open(fixture)) {
                Bitmap image = BitmapFactory.decodeStream(input);
                if (image == null) throw new AssertionError("Unable to load formula fixture");
                String latex = FormulaOcr.INSTANCE.recognize(getTargetContext(), image).replace(" ", "");
                if (!latex.contains("x") || !latex.contains("=") || (fixture.equals("2.png") && !latex.contains("y")))
                    throw new AssertionError("Unexpected LaTeX: " + latex);
            }
        }
    }
}
