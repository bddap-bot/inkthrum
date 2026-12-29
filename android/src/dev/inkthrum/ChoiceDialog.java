package dev.inkthrum;

import android.app.AlertDialog;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Keep native list scrolling and keyboard activation, but never select by swiping across a row. */
final class ChoiceDialog extends AlertDialog.Builder {
    private final HomeActivity owner;
    ChoiceDialog(HomeActivity home) { super(home); owner = home; }

    @Override public AlertDialog create() {
        AlertDialog dialog = super.create();
        if (dialog.getListView() != null) guard(dialog.getListView());
        owner.track(dialog);
        return dialog;
    }

    static void guard(View view) {
        int slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        view.setOnTouchListener(new View.OnTouchListener() {
            private float x, y;
            private boolean scrolling, cancelled;

            @Override public boolean onTouch(View target, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    x = event.getX();
                    y = event.getY();
                    scrolling = cancelled = false;
                }
                if (cancelled) return true;
                if (!scrolling && (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)) {
                    float dx = Math.abs(event.getX() - x), dy = Math.abs(event.getY() - y);
                    if (dx > slop && dx > dy) {
                        MotionEvent cancel = MotionEvent.obtain(event);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        target.onTouchEvent(cancel);
                        cancel.recycle();
                        cancelled = true;
                        return true;
                    }
                    scrolling = dy > slop;
                }
                return false;
            }
        });
    }
}
