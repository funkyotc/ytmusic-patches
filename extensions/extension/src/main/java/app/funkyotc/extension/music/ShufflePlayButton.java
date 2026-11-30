package app.funkyotc.extension.music;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.RelativeLayout;

@SuppressWarnings("unused")
public final class ShufflePlayButton {

    private static final String TAG = "funkyShuffle";
    private static final String PREFERENCE_KEY = "funky_shuffle_play_button";
    private static final String VIEW_TAG = "funky_shuffle_play_button";

    private static String browseId = "";
    private static java.lang.ref.WeakReference<View> rootRef = new java.lang.ref.WeakReference<>(null);

    /** Injection point. */
    public static void setRootView(View root) {
        Log.d(TAG, "setRootView: " + root);
        rootRef = new java.lang.ref.WeakReference<>(root);
        tryAddButton();
    }

    /** Injection point. */
    public static void setBrowseId(String id) {
        browseId = id != null ? id : "";
        Log.d(TAG, "setBrowseId: " + browseId);
        tryAddButton();
    }

    private static void tryAddButton() {
        try {
            View root = rootRef.get();
            if (root == null) {
                Log.d(TAG, "tryAddButton: no root view yet");
                return;
            }
            if (!browseId.startsWith("VL")) {
                Log.d(TAG, "tryAddButton: not a playlist: " + browseId);
                return;
            }

            Context context = root.getContext();
            SharedPreferences preferences = context.getSharedPreferences(
                    context.getPackageName() + "_preferences", Context.MODE_PRIVATE);
            boolean enabled = preferences.getBoolean(PREFERENCE_KEY, false);
            Log.d(TAG, "tryAddButton: preference=" + enabled);
            if (!enabled) return;

            int anchorId = context.getResources().getIdentifier(
                    "top_level_menu_buttons_anchor", "id", context.getPackageName());
            int contextualId = context.getResources().getIdentifier(
                    "contextual_menu_anchor", "id", context.getPackageName());
            int subtitleId = context.getResources().getIdentifier(
                    "entity_header_subtitle_container", "id", context.getPackageName());
            int drawableId = context.getResources().getIdentifier(
                    "yt_outline_experimental_shuffle_vd_theme_24", "drawable", context.getPackageName());
            if (anchorId == 0 || drawableId == 0) return;

            View anchor = root.findViewById(anchorId);
            if (anchor == null || !(anchor.getParent() instanceof ViewGroup)) return;
            ViewGroup container = (ViewGroup) anchor.getParent();
            if (container.findViewWithTag(VIEW_TAG) != null) return;

            float density = context.getResources().getDisplayMetrics().density;
            int size = (int) (36 * density);
            int margin = (int) (8 * density);

            ImageView button = new ImageView(context);
            button.setTag(VIEW_TAG);
            button.setImageResource(drawableId);
            button.setContentDescription("Shuffle play");

            if (container instanceof RelativeLayout) {
                RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(size, size);
                if (subtitleId != 0) params.addRule(RelativeLayout.BELOW, subtitleId);
                int toEndOf = contextualId != 0 ? contextualId : anchorId;
                params.addRule(RelativeLayout.END_OF, toEndOf);
                params.setMarginStart(margin);
                button.setLayoutParams(params);
            } else {
                button.setLayoutParams(new ViewGroup.LayoutParams(size, size));
            }

            container.addView(button);
            Log.d(TAG, "tryAddButton: button added");
            button.setOnClickListener(v -> {
                String id = browseId;
                if (!id.startsWith("VL")) return;
                Intent intent = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://music.youtube.com/watch?list=" + id + "&shuffle=1"));
                intent.setPackage(context.getPackageName());
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
            });
        } catch (Exception ex) {
            Log.e(TAG, "onHeaderCreated failure", ex);
        }
    }
}
