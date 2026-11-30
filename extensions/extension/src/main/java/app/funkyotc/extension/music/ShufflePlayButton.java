package app.funkyotc.extension.music;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.RelativeLayout;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("unused")
public final class ShufflePlayButton {

    private static final String TAG = "funkyShuffle";
    private static final String PREFERENCE_KEY = "funky_shuffle_play_button";
    private static final String VIEW_TAG = "funky_shuffle_play_button";
    private static final String COMMENT_ICON = "yt_outline_message_bubble_right_vd_theme_24";
    private static final String SHUFFLE_ICON = "yt_outline_experimental_shuffle_vd_theme_24";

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
        View root = rootRef.get();
        if (root != null) root.postDelayed(ShufflePlayButton::tryAddButton, 500);
    }

    /** Injection point for the helper that returns the id without the VL prefix. */
    public static void setBrowseIdWithoutPrefix(String id) {
        if (id != null && !id.isEmpty()) setBrowseId("VL" + id);
    }

    private static void tryAddButton() {
        try {
            View root = rootRef.get();
            if (root == null) {
                Log.d(TAG, "tryAddButton: no root view yet");
                return;
            }
            Log.d(TAG, "tryAddButton: browseId=" + browseId);

            Context context = root.getContext();
            boolean enabled = isPreferenceEnabled(context);
            Log.d(TAG, "tryAddButton: preference=" + enabled);
            if (!enabled) return;

            int shuffleDrawableId = context.getResources().getIdentifier(
                    SHUFFLE_ICON, "drawable", context.getPackageName());
            if (shuffleDrawableId == 0) return;

            // Preferred: repurpose the existing comment button in the header button row.
            if (replaceCommentButton(root, context, shuffleDrawableId)) return;

            // Fallback: add a standalone button beside the header buttons.
            addStandaloneButton(root, context, shuffleDrawableId);
        } catch (Exception ex) {
            Log.e(TAG, "tryAddButton failure", ex);
        }
    }

    private static boolean replaceCommentButton(View root, Context context, int shuffleDrawableId) {
        int commentDrawableId = context.getResources().getIdentifier(
                COMMENT_ICON, "drawable", context.getPackageName());
        if (commentDrawableId == 0) return false;

        Drawable commentDrawable = context.getDrawable(commentDrawableId);
        if (commentDrawable == null) return false;
        Drawable.ConstantState commentState = commentDrawable.getConstantState();

        List<ImageView> imageViews = new ArrayList<>();
        collectImageViews(root, imageViews);
        for (ImageView imageView : imageViews) {
            Drawable current = imageView.getDrawable();
            if (current == null || current.getConstantState() != commentState) continue;
            if (VIEW_TAG.equals(imageView.getTag())) return true;

            imageView.setImageResource(shuffleDrawableId);
            imageView.setContentDescription("Shuffle play");
            imageView.setTag(VIEW_TAG);
            imageView.setOnClickListener(shuffleListener(context));
            Log.d(TAG, "tryAddButton: replaced comment button");
            return true;
        }
        return false;
    }

    private static void collectImageViews(View view, List<ImageView> output) {
        if (view instanceof ImageView) output.add((ImageView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectImageViews(group.getChildAt(i), output);
            }
        }
    }

    private static void addStandaloneButton(View root, Context context, int shuffleDrawableId) {
        int anchorId = context.getResources().getIdentifier(
                "top_level_menu_buttons_anchor", "id", context.getPackageName());
        int contextualId = context.getResources().getIdentifier(
                "contextual_menu_anchor", "id", context.getPackageName());
        int subtitleId = context.getResources().getIdentifier(
                "entity_header_subtitle_container", "id", context.getPackageName());
        if (anchorId == 0) return;

        View anchor = root.findViewById(anchorId);
        if (anchor == null || !(anchor.getParent() instanceof ViewGroup)) return;
        ViewGroup container = (ViewGroup) anchor.getParent();
        if (container.findViewWithTag(VIEW_TAG) != null) return;

        float density = context.getResources().getDisplayMetrics().density;
        int size = (int) (36 * density);
        int margin = (int) (8 * density);

        ImageView button = new ImageView(context);
        button.setTag(VIEW_TAG);
        button.setImageResource(shuffleDrawableId);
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
        button.setOnClickListener(shuffleListener(context));
        Log.d(TAG, "tryAddButton: standalone button added");
    }

    private static boolean isPreferenceEnabled(Context context) {
        String defaultName = context.getPackageName() + "_preferences";
        String[] names = { defaultName, "preferences", "funky_settings" };
        android.content.Context[] contexts = { context };
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            contexts = new android.content.Context[] { context, context.createDeviceProtectedStorageContext() };
        }
        for (android.content.Context candidate : contexts) {
            for (String name : names) {
                SharedPreferences preferences = candidate.getSharedPreferences(name, Context.MODE_PRIVATE);
                if (preferences.getBoolean(PREFERENCE_KEY, false)) {
                    Log.d(TAG, "isPreferenceEnabled: found in " + name
                            + (candidate == context ? " (credential)" : " (device protected)"));
                    return true;
                }
            }
        }
        java.io.File dir = new java.io.File(context.getFilesDir().getParentFile(), "shared_prefs");
        java.io.File[] files = dir.listFiles();
        StringBuilder found = new StringBuilder();
        if (files != null) {
            for (java.io.File file : files) found.append(file.getName()).append(' ');
        }
        Log.d(TAG, "isPreferenceEnabled: not found; files=" + found);
        return false;
    }

    private static View.OnClickListener shuffleListener(Context context) {
        return v -> {
            String id = browseId;
            if (id.startsWith("VL")) {
                Intent intent = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://music.youtube.com/watch?list=" + id + "&shuffle=1"));
                intent.setPackage(context.getPackageName());
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return;
            }

            // No playlist id available: press Play, then enable the player's shuffle button.
            Log.d(TAG, "shuffleListener: fallback to play + shuffle buttons");
            View root = rootRef.get();
            if (root == null) return;
            int playId = context.getResources().getIdentifier(
                    "music_play_button", "id", context.getPackageName());
            View playButton = root.findViewById(playId);
            if (playButton != null) playButton.performClick();
            root.postDelayed(() -> clickShuffleButton(context, root), 1500);
        };
    }

    private static void clickShuffleButton(Context context, View root) {
        View windowView = root.getRootView();
        String[] shuffleIds = {
                "playback_queue_shuffle_button_view",
                "overlay_queue_shuffle_button_view"
        };
        for (String name : shuffleIds) {
            int id = context.getResources().getIdentifier(name, "id", context.getPackageName());
            if (id == 0) continue;
            View button = windowView.findViewById(id);
            if (button == null) continue;
            button.performClick();
            Log.d(TAG, "clickShuffleButton: clicked " + name);
            return;
        }
        Log.d(TAG, "clickShuffleButton: no shuffle button found");
    }
}
