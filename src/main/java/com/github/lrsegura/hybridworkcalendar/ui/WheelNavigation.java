package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.Objects;
import java.util.function.IntConsumer;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;

/**
 * Turns the mouse wheel, or the same gesture on a touchpad, over the content of a calendar into
 * steps to the previous or next period (RF-20). Each calendar has its own.
 *
 * <p>AWT gives a wheel event to the closest ancestor of the component under the pointer that
 * listens to the wheel, and to no other. One listener on the area is therefore enough for all the
 * dates, labels and gaps in it, and an event is never handled twice.
 *
 * <p>Rotation is added up until it makes a whole notch, so that the many small movements of a
 * touchpad do not change the period one by one. A step uses up all of it, however large the
 * movement was, and steps in the same direction are at least {@link #MINIMUM_INTERVAL_MILLIS}
 * apart: what is left over is discarded, never kept for later. It uses the times of the events, and
 * no timer.
 */
final class WheelNavigation {

    /** Least time between two steps in the same direction. */
    static final int MINIMUM_INTERVAL_MILLIS = 120;
    /** After this time without movement, a part of a notch is forgotten. */
    static final int IDLE_MILLIS = 400;

    // Parts of a notch such as 0.1 do not add up to exactly 1.
    private static final double WHOLE_NOTCH = 1 - 1e-6;
    private static final int MODIFIERS = InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK
            | InputEvent.SHIFT_DOWN_MASK | InputEvent.META_DOWN_MASK | InputEvent.ALT_GRAPH_DOWN_MASK;

    private final JComponent calendar;
    private final JComponent area;
    private final IntConsumer listener;

    private double rotation;
    private long lastMovement;
    private int lastStep;
    private long lastStepTime;

    private WheelNavigation(JComponent calendar, JComponent area, IntConsumer listener) {
        this.calendar = Objects.requireNonNull(calendar, "Calendar must not be null.");
        this.area = Objects.requireNonNull(area, "Area must not be null.");
        this.listener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /**
     * Listens to the wheel over an area, once its components have been added to it.
     *
     * @param calendar the calendar, whose wheel does nothing while it is hidden or disabled
     * @param area     the part of the calendar where the wheel changes the period
     * @param listener receives -1 for the previous period or 1 for the next one
     */
    static WheelNavigation install(JComponent calendar, JComponent area, IntConsumer listener) {
        WheelNavigation navigation = new WheelNavigation(calendar, area, listener);
        area.addMouseWheelListener(navigation::onWheel);
        // Only the component under the pointer is told that the pointer left it.
        navigation.forgetOnExit(area);
        return navigation;
    }

    private void forgetOnExit(Component component) {
        component.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent event) {
                if (!area.contains(SwingUtilities.convertPoint(event.getComponent(), event.getPoint(), area))) {
                    reset();
                }
            }
        });
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                forgetOnExit(child);
            }
        }
    }

    private void onWheel(MouseWheelEvent event) {
        // Shift and the wheel is also how AWT reports a horizontal movement.
        if (event.isConsumed() || (event.getModifiersEx() & MODIFIERS) != 0
                || !calendar.isVisible() || !calendar.isEnabled() || !area.contains(event.getPoint())) {
            return;
        }
        event.consume();
        int step = stepFor(event.getPreciseWheelRotation(), event.getWhen());
        if (step != 0) {
            hideToolTip();
            listener.accept(step);
        }
    }

    /**
     * The pointer does not move, so a tooltip would stay and describe a date that is not there any
     * more. Disabling the tooltips is how Swing hides the one shown; the next movement shows another.
     */
    private static void hideToolTip() {
        ToolTipManager toolTips = ToolTipManager.sharedInstance();
        if (toolTips.isEnabled()) {
            toolTips.setEnabled(false);
            toolTips.setEnabled(true);
        }
    }

    /** The period to go to after a movement: -1 for the previous one, 1 for the next one, 0 to stay. */
    private int stepFor(double movement, long when) {
        if (movement == 0) {
            return 0;
        }
        int direction = movement < 0 ? -1 : 1;
        if (!isWithin(IDLE_MILLIS, lastMovement, when) || rotation * direction < 0) {
            rotation = 0;
        }
        lastMovement = when;
        rotation += movement;
        if (Math.abs(rotation) < WHOLE_NOTCH) {
            return 0;
        }
        rotation = 0;
        if (direction == lastStep && isWithin(MINIMUM_INTERVAL_MILLIS, lastStepTime, when)) {
            return 0;
        }
        lastStep = direction;
        lastStepTime = when;
        return direction;
    }

    /** Whether less than an interval has passed; not if the system clock was set back meanwhile. */
    private static boolean isWithin(int millis, long since, long when) {
        return when >= since && when - since < millis;
    }

    /** Forgets an unfinished movement: what comes next is another gesture. */
    void reset() {
        rotation = 0;
        lastStep = 0;
    }
}
