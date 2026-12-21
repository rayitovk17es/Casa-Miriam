package es.casa.miriam;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Abre el panel cuando la tablet termina de encenderse. */
public class ArranqueReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Intent abrir = new Intent(context, MainActivity.class);
        abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(abrir);
    }
}
