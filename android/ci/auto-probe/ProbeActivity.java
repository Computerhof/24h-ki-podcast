package probe;

import android.app.Activity;
import android.content.ComponentName;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;

/**
 * Verbindet sich wie Android Auto mit dem Browse-Dienst der App und schickt Befehle.
 *
 * <p>Entweder „cmd“ „n“-mal direkt hintereinander, oder „cmds“: eine Folge, durch Kommas getrennt, z. B.
 * {@code play,wait:300,next,next}. Befehle: play, pause, next, previous (Bildschirmtasten), keynext,
 * keyprevious (Lenkrad als Medientaste), media:&lt;Kennung&gt; (Folge im Auto antippen), wait:&lt;ms&gt;, sonst
 * der Name einer Zusatztaste (±30 s).
 */
public class ProbeActivity extends Activity {
    private MediaBrowser browser;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String target = getIntent().getStringExtra("target");
        String sequence = getIntent().getStringExtra("cmds");
        if (sequence == null) {
            String command = getIntent().getStringExtra("cmd");
            int count = getIntent().getIntExtra("n", 1);
            StringBuilder built = new StringBuilder();
            for (int i = 0; i < count; i++) built.append(i == 0 ? "" : ",").append(command);
            sequence = built.toString();
        }
        String[] commands = sequence.split(",");
        ComponentName service =
                new ComponentName(target, "io.github.computerhof.kipodcast.playback.PlaybackService");
        browser = new MediaBrowser(this, service, new MediaBrowser.ConnectionCallback() {
            @Override
            public void onConnected() {
                MediaController controller = new MediaController(ProbeActivity.this, browser.getSessionToken());
                run(controller, commands, 0);
            }

            @Override
            public void onConnectionFailed() {
                Log.e("AutoProbe", "keine Verbindung zu " + service);
                finish();
            }
        }, null);
        browser.connect();
    }

    /** Schickt die Befehle ab [index]; „wait“ verschiebt den Rest. */
    private void run(MediaController controller, String[] commands, int index) {
        for (int i = index; i < commands.length; i++) {
            String command = commands[i];
            if (command.startsWith("wait:")) {
                int next = i + 1;
                handler.postDelayed(() -> run(controller, commands, next), Long.parseLong(command.substring(5)));
                return;
            }
            send(controller, command);
        }
        Log.i("AutoProbe", "gesendet: " + String.join(",", commands));
        handler.postDelayed(this::finish, 1500);
    }

    private static void send(MediaController controller, String command) {
        MediaController.TransportControls controls = controller.getTransportControls();
        if (command.startsWith("media:")) {
            controls.playFromMediaId(command.substring(6), null);
            return;
        }
        switch (command) {
            case "play": controls.play(); break;
            case "pause": controls.pause(); break;
            case "next": controls.skipToNext(); break;
            case "previous": controls.skipToPrevious(); break;
            case "keynext": key(controller, KeyEvent.KEYCODE_MEDIA_NEXT); break;
            case "keyprevious": key(controller, KeyEvent.KEYCODE_MEDIA_PREVIOUS); break;
            default: controls.sendCustomAction(command, null);
        }
    }

    private static void key(MediaController controller, int code) {
        controller.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        controller.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        browser.disconnect();
        super.onDestroy();
    }
}
