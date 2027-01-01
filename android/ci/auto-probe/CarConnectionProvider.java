package probe;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * Sagt wie Android Auto, ob das Telefon mit einem Auto verbunden ist (Gegenstück zu
 * {@code androidx.car.app.connection.CarConnection}: 0 = nicht verbunden, 2 = Android Auto), und meldet
 * Änderungen per Broadcast.
 *
 * <p>Umschalten: {@code adb shell content call --uri content://androidx.car.app.connection --method set --arg 2}
 */
public class CarConnectionProvider extends ContentProvider {
    private static final String STATE = "CarConnectionState";

    private SharedPreferences preferences() {
        return getContext().getSharedPreferences("car", Context.MODE_PRIVATE);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        MatrixCursor cursor = new MatrixCursor(new String[] {STATE});
        cursor.addRow(new Object[] {preferences().getInt(STATE, 0)});
        return cursor;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!"set".equals(method)) return null;
        preferences().edit().putInt(STATE, Integer.parseInt(arg)).commit();
        getContext().sendBroadcast(new Intent("androidx.car.app.connection.action.CAR_CONNECTION_UPDATED"));
        Bundle result = new Bundle();
        result.putInt(STATE, preferences().getInt(STATE, 0));
        return result;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }
}
