// Pegasus Frontend
// Copyright (C) 2017-2021  Mátyás Mustoha
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program. If not, see <http://www.gnu.org/licenses/>.


package org.pegasus_frontend.android;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;


// Lets a theme ask for a picture from the phone. The theme opens the address
// pegasus-pick-icon://pick?dest=<file.png>, the user chooses a picture, and a
// square copy of it is saved to that file. Only Pegasus itself can start this.
public class PickIconActivity extends Activity {
    private static final int REQUEST = 1;
    private static final int SIZE = 512;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null)
            return; // recreated, the picker is already open

        final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQUEST);
        }
        catch (Exception e) {
            fail();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        final Uri source = (result == RESULT_OK && data != null) ? data.getData() : null;
        final Uri asked = getIntent().getData();
        final String dest = asked != null ? asked.getQueryParameter("dest") : null;
        if (source == null || dest == null || !dest.endsWith(".png")) {
            finish();
            return;
        }

        new Thread(() -> {
            try {
                save(square(load(source)), new File(dest));
                runOnUiThread(this::finish);
            }
            catch (Exception | OutOfMemoryError e) {
                Log.w("PickIcon", "could not use the picture", e);
                runOnUiThread(this::fail);
            }
        }).start();
    }

    private void fail() {
        Toast.makeText(this, "Could not use that picture", Toast.LENGTH_LONG).show();
        finish();
    }

    private Bitmap load(Uri uri) throws IOException {
        // Also turns photos the right way up
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(getContentResolver(), uri),
                (decoder, info, src) -> {
                    final int w = info.getSize().getWidth();
                    final int h = info.getSize().getHeight();
                    final float scale = Math.min(1f, (float) SIZE / Math.min(w, h));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                });
        }

        final BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, options);
        }
        options.inSampleSize = Math.max(1, Math.min(options.outWidth, options.outHeight) / SIZE);
        options.inJustDecodeBounds = false;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            final Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null)
                throw new IOException("not a picture");
            return bitmap;
        }
    }

    private static Bitmap square(Bitmap bitmap) {
        final int side = Math.min(bitmap.getWidth(), bitmap.getHeight());
        final Bitmap cut = Bitmap.createBitmap(bitmap,
            (bitmap.getWidth() - side) / 2, (bitmap.getHeight() - side) / 2, side, side);
        return side > SIZE ? Bitmap.createScaledBitmap(cut, SIZE, SIZE, true) : cut;
    }

    private static void save(Bitmap bitmap, File dest) throws IOException {
        final File dir = dest.getParentFile();
        dir.mkdirs();
        try {
            new File(dir, ".nomedia").createNewFile(); // keeps icons out of the photo gallery
        }
        catch (IOException e) {
            Log.w("PickIcon", "could not hide icons from the gallery", e);
        }
        final File part = new File(dir, dest.getName() + ".part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                throw new IOException("could not write");
        }
        if (!part.renameTo(dest))
            throw new IOException("could not rename");

        // Files are named <game>-<time>.png: drop earlier pictures of this game
        final String name = dest.getName();
        final int dash = name.lastIndexOf('-');
        final File[] files = dir.listFiles();
        if (dash <= 0 || files == null)
            return;
        for (File file : files) {
            final String other = file.getName();
            if (!other.equals(name) && other.endsWith(".png") && other.lastIndexOf('-') == dash
                && other.startsWith(name.substring(0, dash + 1)))
                file.delete();
        }
    }
}
