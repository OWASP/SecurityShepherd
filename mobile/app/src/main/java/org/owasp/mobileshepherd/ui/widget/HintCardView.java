package org.owasp.mobileshepherd.ui.widget;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;

import org.owasp.mobileshepherd.R;

/**
 * The introductory card shown at the top of every lesson and challenge: the sheep avatar next to a
 * short description, in one shared style. Set the text with app:hintText.
 */
public class HintCardView extends MaterialCardView {

    public HintCardView(Context context) {
        this(context, null);
    }

    public HintCardView(Context context, AttributeSet attrs) {
        this(context, attrs, com.google.android.material.R.attr.materialCardViewStyle);
    }

    public HintCardView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        float density = context.getResources().getDisplayMetrics().density;
        setRadius(16 * density);
        setCardElevation(2 * density);
        setCardBackgroundColor(ContextCompat.getColor(context, R.color.card_lesson_bg));
        setStrokeColor(ContextCompat.getColor(context, R.color.card_lesson_stroke));
        setStrokeWidth((int) (2 * density));

        LayoutInflater.from(context).inflate(R.layout.view_hint_card, this, true);

        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.HintCardView);
            try {
                TextView text = findViewById(R.id.hint_text);
                text.setText(a.getText(R.styleable.HintCardView_hintText));
            } finally {
                a.recycle();
            }
        }
    }
}
