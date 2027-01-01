package probe;

import android.app.Activity;
import android.content.ComponentName;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;

/**
 * Verbindet sich wie Android Auto mit dem Browse-Dienst der App und schickt den Befehl „cmd“ „n“-mal
 * direkt hintereinander: next, previous (Bildschirmtasten), keynext, keyprevious (Lenkrad als
 * Medientaste) oder den Namen einer Zusatztaste (±30 s).
 */
public class ProbeActivity extends Activity {
    private MediaBrowser browser;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String target = getIntent().getStringExtra("target");
        String command = getIntent().getStringExtra("cmd");
        int count = getIntent().getIntExtra("n", 1);
        ComponentName service =
                new ComponentName(target, "io.github.computerhof.kipodcast.playback.PlaybackService");
        browser = new MediaBrowser(this, service, new MediaBrowser.ConnectionCallback() {
            @Override
            public void onConnected() {
                MediaController controller = new MediaController(ProbeActivity.this, browser.getSessionToken());
                for (int i = 0; i < count; i++) send(controller, command);
                Log.i("AutoProbe", "gesendet: " + count + " x " + command);
                getWindow().getDecorView().postDelayed(() -> finish(), 1500);
            }

            @Override
            public void onConnectionFailed() {
                Log.e("AutoProbe", "keine Verbindung zu " + service);
                finish();
            }
        }, null);
        browser.connect();
    }

    private static void send(MediaController controller, String command) {
        switch (command) {
            case "next": controller.getTransportControls().skipToNext(); break;
            case "previous": controller.getTransportControls().skipToPrevious(); break;
            case "keynext": key(controller, KeyEvent.KEYCODE_MEDIA_NEXT); break;
            case "keyprevious": key(controller, KeyEvent.KEYCODE_MEDIA_PREVIOUS); break;
            default: controller.getTransportControls().sendCustomAction(command, null);
        }
    }

    private static void key(MediaController controller, int code) {
        controller.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        controller.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    @Override
    protected void onDestroy() {
        browser.disconnect();
        super.onDestroy();
    }
}
