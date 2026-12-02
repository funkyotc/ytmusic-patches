package app.funkyotc.extension.music;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.RelativeLayout;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SuppressWarnings("unused")
public final class ShufflePlayButton {

    private static final String TAG = "funkyShuffle";
    private static final String PREFERENCE_KEY = "funky_shuffle_play_button";
    private static final String VIEW_TAG = "funky_shuffle_play_button";
    private static final String SHUFFLE_DESC = "Shuffle play";
    private static final String COMMENT_ICON = "yt_outline_message_bubble_right_vd_theme_24";
    private static final String SHUFFLE_ICON = "yt_outline_experimental_shuffle_vd_theme_24";
    private static final String COMPONENT_HOST_CLASS = "com.facebook.litho.ComponentHost";

    private static final Pattern PLAYLIST_ID_PATTERN = Pattern.compile(
            "(?:VL)?((?:PL|OLAK5uy_|RDCLAK5uy_|RDTMAK5uy_|RDAMPL|RDAMVM|RDEM|RDQM|UU|FL|LL)[A-Za-z0-9_-]{14,48})");

    private static final Set<View> observedContainers =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<View> replacedButtons =
            Collections.newSetFromMap(new WeakHashMap<>());

    private static String browseId = "";
    private static WeakReference<View> rootRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> elementsContainerRef = new WeakReference<>(null);

    /** Injection point. */
    public static void setRootView(View root) {
        Log.d(TAG, "setRootView: " + root);
        View previous = rootRef.get();
        if (root != null && root != previous) {
            elementsContainerRef = new WeakReference<>(null);
            browseId = "";
        }
        rootRef = new WeakReference<>(root);
        if (root instanceof ViewGroup) {
            attachLayoutObserver((ViewGroup) root);
        }
        scheduleAttempts(root);
    }

    /** Injection point from MusicElementHeaderPresenter.gU. */
    public static void setElementHeaderContainer(ViewGroup container) {
        Log.d(TAG, "setElementHeaderContainer: " + container);
        ViewGroup previous = elementsContainerRef.get();
        if (container != null && container != previous) {
            browseId = "";
        }
        elementsContainerRef = new WeakReference<>(container);
        attachLayoutObserver(container);
        scheduleAttempts(container);
    }

    /** Injection point from MusicElementHeaderPresenter.gU. */
    public static void setElementHeaderBytes(byte[] protoBytes) {
        if (protoBytes == null || protoBytes.length == 0) return;
        String extracted = extractPlaylistId(protoBytes);
        Log.d(TAG, "setElementHeaderBytes: len=" + protoBytes.length + " extracted=" + extracted);
        if (!extracted.isEmpty()) {
            browseId = extracted;
        }
        View target = elementsContainerRef.get();
        if (target == null) target = rootRef.get();
        scheduleAttempts(target);
    }

    /** Injection point. */
    public static void setBrowseId(String id) {
        String normalized = normalizePlaylistId(id);
        Log.d(TAG, "setBrowseId: raw=" + id + " normalized=" + normalized);
        if (!normalized.isEmpty()) {
            browseId = normalized;
        }
        View target = elementsContainerRef.get();
        if (target == null) target = rootRef.get();
        scheduleAttempts(target);
    }

    /** Injection point for the helper that returns the id without the VL prefix. */
    public static void setBrowseIdWithoutPrefix(String id) {
        if (id != null && !id.isEmpty()) setBrowseId(id);
    }

    private static void scheduleAttempts(View view) {
        tryAddButton();
        if (view != null) {
            view.post(ShufflePlayButton::tryAddButton);
            view.postDelayed(ShufflePlayButton::tryAddButton, 150);
            view.postDelayed(ShufflePlayButton::tryAddButton, 500);
            view.postDelayed(ShufflePlayButton::tryAddButton, 1200);
        }
    }

    private static void attachLayoutObserver(ViewGroup container) {
        if (container == null) return;
        if (!observedContainers.add(container)) return;
        container.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                ViewGroup currentElements = elementsContainerRef.get();
                View currentRoot = rootRef.get();
                boolean stillActive = (currentElements == container || currentRoot == container)
                        && container.isAttachedToWindow();
                if (!stillActive) {
                    observedContainers.remove(container);
                    if (container.getViewTreeObserver().isAlive()) {
                        container.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    }
                    return;
                }
                tryAddButton();
            }
        });
    }

    private static String normalizePlaylistId(String id) {
        if (id == null || id.isEmpty()) return "";
        if ("FEmusic_liked_videos".equals(id) || "VLLM".equals(id) || "LM".equals(id)) {
            return "LM";
        }
        String stripped = (id.startsWith("VL") && id.length() > 2) ? id.substring(2) : id;
        if ("LM".equals(stripped)) return "LM";
        Matcher matcher = PLAYLIST_ID_PATTERN.matcher(stripped);
        if (matcher.matches()) {
            return matcher.group(1);
        }
        return "";
    }

    private static String extractPlaylistId(byte[] protoBytes) {
        try {
            String ascii = new String(protoBytes, StandardCharsets.ISO_8859_1);
            Matcher matcher = PLAYLIST_ID_PATTERN.matcher(ascii);
            if (matcher.find()) {
                return matcher.group(1);
            }
            if (ascii.contains("VLLM") || ascii.contains("FEmusic_liked_videos")) {
                return "LM";
            }
        } catch (Exception ex) {
            Log.e(TAG, "extractPlaylistId failure", ex);
        }
        return "";
    }

    private static void tryAddButton() {
        try {
            ViewGroup elementsContainer = elementsContainerRef.get();
            View root = rootRef.get();
            View searchRoot = elementsContainer != null ? elementsContainer : root;
            if (searchRoot == null) {
                return;
            }

            Context context = searchRoot.getContext();
            boolean enabled = isPreferenceEnabled(context);
            if (!enabled) {
                Log.d(TAG, "tryAddButton: preference=false");
                return;
            }

            int shuffleDrawableId = context.getResources().getIdentifier(
                    SHUFFLE_ICON, "drawable", context.getPackageName());
            if (shuffleDrawableId == 0) {
                Log.d(TAG, "tryAddButton: shuffle drawable not found");
                return;
            }

            // 1. Preferred: replace "View comments" (or "Share") in the active header (Litho or XML).
            if (replaceHeaderButton(searchRoot, context, shuffleDrawableId)) return;

            // 2. Fallback: legacy XML comment button matched by drawable (only when not on a Litho header).
            if (elementsContainer == null && root != null) {
                replaceCommentButton(root, context, shuffleDrawableId);
            }
        } catch (Exception ex) {
            Log.e(TAG, "tryAddButton failure", ex);
        }
    }

    private static boolean replaceHeaderButton(View root, Context context, int shuffleDrawableId) {
        if (findAlreadyReplacedButton(root) != null) {
            return true;
        }

        // Prefer "View comments" (public playlists). Fall back to "Share" (private playlists,
        // mixes, albums) only when a header Play button is also present.
        View targetButton = findCommentButtonByDescription(root);
        String replacedKind = "comment";
        if (targetButton == null && hasHeaderPlayButton(root, context)) {
            targetButton = findShareButtonByDescription(root);
            replacedKind = "share";
        }
        if (targetButton == null) {
            return false;
        }

        ImageView iconView = findFirstImageView(targetButton);
        if (iconView != null) {
            iconView.setImageResource(shuffleDrawableId);
            iconView.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN);
        }

        // Neutralize Litho/Elements touch and gesture listeners so tapping doesn't open Comments/Share.
        targetButton.setOnTouchListener(null);
        targetButton.setOnLongClickListener(null);
        targetButton.setOnContextClickListener(null);
        clearLithoDispatchTouchHook(targetButton);

        targetButton.setContentDescription(SHUFFLE_DESC);
        targetButton.setClickable(true);
        targetButton.setOnClickListener(shuffleListener(context));
        replacedButtons.add(targetButton);
        Log.d(TAG, "tryAddButton: replaced header " + replacedKind + " button (playlistId=" + browseId + ")");
        return true;
    }

    private static boolean hasHeaderPlayButton(View root, Context context) {
        if (findPlayButtonByDescription(root) != null) return true;
        int playId = context.getResources().getIdentifier(
                "music_play_button", "id", context.getPackageName());
        return playId != 0 && root.findViewById(playId) != null;
    }

    /**
     * Litho's ComponentHost can dispatch touch events to an internal hook before calling
     * super.dispatchTouchEvent(). Clear any field on ComponentHost whose type exposes a
     * (View, MotionEvent) handler so Elements' tap/touch logic cannot fire alongside our click.
     */
    private static void clearLithoDispatchTouchHook(View view) {
        if (view == null || !COMPONENT_HOST_CLASS.equals(view.getClass().getName())) return;
        try {
            for (Field field : view.getClass().getDeclaredFields()) {
                Class<?> fieldType = field.getType();
                if (fieldType.isPrimitive() || fieldType.isArray()) continue;
                String typeName = fieldType.getName();
                if (typeName.startsWith("java.") || typeName.startsWith("android.")) continue;
                field.setAccessible(true);
                Object value = field.get(view);
                if (value == null) continue;
                if (hasViewMotionEventMethod(fieldType)) {
                    field.set(view, null);
                    Log.d(TAG, "clearLithoDispatchTouchHook: cleared " + field.getName() + " (" + typeName + ")");
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "clearLithoDispatchTouchHook failed", t);
        }
    }

    private static boolean hasViewMotionEventMethod(Class<?> type) {
        for (Method method : type.getDeclaredMethods()) {
            Class<?>[] params = method.getParameterTypes();
            if (params.length == 2 && params[0] == View.class && params[1] == MotionEvent.class) {
                return true;
            }
        }
        return false;
    }

    private static View findCommentButtonByDescription(View view) {
        if (view == null) return null;
        CharSequence desc = view.getContentDescription();
        if (desc != null && view.isClickable()) {
            String lower = desc.toString().toLowerCase(Locale.ROOT);
            if (lower.equals("view comments") || lower.equals("comments") || lower.contains("comment")) {
                return view;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findCommentButtonByDescription(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findShareButtonByDescription(View view) {
        if (view == null) return null;
        CharSequence desc = view.getContentDescription();
        if (desc != null && view.isClickable()) {
            String lower = desc.toString().toLowerCase(Locale.ROOT);
            if (lower.equals("share") || lower.startsWith("share ")) {
                return view;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findShareButtonByDescription(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findAlreadyReplacedButton(View view) {
        if (view == null) return null;
        if (replacedButtons.contains(view) && SHUFFLE_DESC.equals(view.getContentDescription())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findAlreadyReplacedButton(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ImageView findFirstImageView(View view) {
        if (view instanceof ImageView) return (ImageView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                ImageView found = findFirstImageView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findPlayButtonByDescription(View view) {
        if (view == null) return null;
        CharSequence desc = view.getContentDescription();
        if (desc != null && view.isClickable()) {
            String lower = desc.toString().toLowerCase(Locale.ROOT);
            if (lower.equals("play") || lower.equals("play all") || lower.startsWith("play ")) {
                return view;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findPlayButtonByDescription(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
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
            if (replacedButtons.contains(imageView)) return true;

            imageView.setImageResource(shuffleDrawableId);
            imageView.setContentDescription(SHUFFLE_DESC);
            imageView.setOnClickListener(shuffleListener(context));
            replacedButtons.add(imageView);
            Log.d(TAG, "tryAddButton: replaced legacy comment button");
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
        button.setContentDescription(SHUFFLE_DESC);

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
        String[] names = { "youtube", defaultName, "preferences", "funky_settings" };
        Context[] contexts = { context };
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            contexts = new Context[] { context, context.createDeviceProtectedStorageContext() };
        }
        for (Context candidate : contexts) {
            for (String name : names) {
                SharedPreferences preferences = candidate.getSharedPreferences(name, Context.MODE_PRIVATE);
                if (preferences.contains(PREFERENCE_KEY)) {
                    return preferences.getBoolean(PREFERENCE_KEY, true);
                }
            }
        }
        return true;
    }

    private static View.OnClickListener shuffleListener(Context context) {
        return v -> {
            String playlistId = normalizePlaylistId(browseId);
            Log.d(TAG, "shuffleListener clicked: playlistId=" + playlistId);
            if (!playlistId.isEmpty()) {
                Intent intent = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://music.youtube.com/watch?list=" + playlistId + "&shuffle=1"));
                intent.setPackage(context.getPackageName());
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                return;
            }

            // Fallback: press the header Play button, then click the player's shuffle button.
            Log.d(TAG, "shuffleListener: fallback to header play + shuffle buttons");
            View searchRoot = elementsContainerRef.get();
            if (searchRoot == null) searchRoot = rootRef.get();
            if (searchRoot == null) return;

            View playButton = findPlayButtonByDescription(searchRoot);
            if (playButton == null) {
                int playId = context.getResources().getIdentifier(
                        "music_play_button", "id", context.getPackageName());
                if (playId != 0) playButton = searchRoot.findViewById(playId);
            }
            if (playButton != null) {
                playButton.performClick();
                View finalRoot = searchRoot;
                searchRoot.postDelayed(() -> clickShuffleButton(context, finalRoot), 1500);
            } else {
                Log.d(TAG, "shuffleListener: no play button found");
            }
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
