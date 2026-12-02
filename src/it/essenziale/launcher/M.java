package it.essenziale.launcher;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;

/**
 * 0.29: i componenti del design system «−minus» (nativo raffinato) costruiti in Java, senza librerie.
 * Ogni misura viene da {@link Tokens}: niente numeri a mano. Le schede dei componenti sono nel design system.
 */
final class M {
    private M() {}

    /** Un dp dai token. */
    static int dp(Context c, int tokenDp) { return U.dp(c, tokenDp); }

    /**
     * La ✕ dei campi di ricerca (correzione 0.29): compare solo con del testo, area di tocco 48 dp, svuota il campo e
     * lascia la tastiera aperta. TalkBack: «Cancella la ricerca».
     */
    static ImageView clearButton(final Activity a, final EditText field) {
        ImageView x = Ic.view(a, "ic_chiudi", U.INK, 20);
        if (x == null) x = new ImageView(a);
        int pad = U.dp(a, (Tokens.TOUCH_MIN - 20) / 2f);
        x.setPadding(pad, pad, pad, pad);
        x.setScaleType(ImageView.ScaleType.FIT_CENTER);
        x.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        x.setContentDescription("Cancella la ricerca");
        x.setClickable(true);
        x.setFocusable(true);
        Press.icon(x, null);
        x.setVisibility(field.getText().length() > 0 ? View.VISIBLE : View.GONE);
        final ImageView fx = x;
        x.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                field.setText("");
                field.requestFocus();
                InputMethodManager im = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (im != null) im.showSoftInput(field, 0);
            }
        });
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable e) { fx.setVisibility(e.length() > 0 ? View.VISIBLE : View.GONE); }
        });
        return x;
    }

    /** Parametri per la ✕ in una riga: un quadrato da 48 dp. */
    static LinearLayout.LayoutParams touchSquare(Context c) {
        return new LinearLayout.LayoutParams(U.dp(c, Tokens.TOUCH_MIN), U.dp(c, Tokens.TOUCH_MIN));
    }
}
