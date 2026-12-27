package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ScrollPaneLayout;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;

import com.formdev.flatlaf.util.UIScale;

/**
 * Content that adapts to the room there is, and scrolls only when it can adapt no further (RF-24):
 * it is as wide as the room, so that it wraps, and as high, so that what can be shortened is. It is
 * larger, and scrolls, only below its minimum height for that width, or below the width of the
 * widest part that cannot be divided. Then a control that gets the focus is scrolled into view.
 */
final class FittingScrollPane extends JScrollPane implements Reflow.WidthAwareComponent {

    private final Page page = new Page();
    private final JComponent content;

    FittingScrollPane(JComponent content) {
        this.content = content;
        page.add(content, BorderLayout.CENTER);
        setLayout(new FittingLayout());
        setViewportView(page);
        setBorder(BorderFactory.createEmptyBorder());
        setViewportBorder(null);
        setOpaque(false);
        getViewport().setOpaque(false);
        getVerticalScrollBar().setUnitIncrement(UIScale.scale(16));
        getHorizontalScrollBar().setUnitIncrement(UIScale.scale(16));
        followFocus(content);
    }

    /** What wraps in it decides whether it scrolls, so its parents lay it out again too. */
    @Override
    public boolean isValidateRoot() {
        return false;
    }

    /** At its minimum it still shows some lines, whatever the content needs. */
    @Override
    public Dimension sizeFor(int width, boolean minimum) {
        Dimension size = Reflow.sizeFor(content, width, minimum);
        return minimum ? new Dimension(size.width, Math.min(size.height, UIScale.scale(60))) : size;
    }

    @Override
    public Dimension getPreferredSize() {
        return isPreferredSizeSet() ? super.getPreferredSize() : Reflow.naturalSize(content);
    }

    boolean isScrolling() {
        return getVerticalScrollBar().isVisible() || getHorizontalScrollBar().isVisible();
    }

    private void followFocus(Component component) {
        // Also what is not focusable yet, such as the dates while there is nothing to choose.
        component.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                // Not after a click, whose release would find another component under it, nor
                // when the window gets the focus back, which is no reason to scroll.
                if (event.getCause() != FocusEvent.Cause.MOUSE_EVENT
                        && event.getCause() != FocusEvent.Cause.ACTIVATION) {
                    Reveal.showFocused(event.getComponent());
                }
            }
        });
        if (component instanceof JTable || component instanceof JTextArea) {
            // They move their row or caret with the keys, and scroll only their own scroll pane to it.
            component.addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent event) {
                    follow(event);
                }

                @Override
                public void keyTyped(KeyEvent event) {
                    follow(event);
                }

                /** Once the key has done what it does, if the focus is still there. */
                private void follow(KeyEvent event) {
                    SwingUtilities.invokeLater(() -> {
                        if (event.getComponent().isFocusOwner()) {
                            Reveal.showFocused(event.getComponent());
                        }
                    });
                }
            });
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                followFocus(child);
            }
        }
    }

    /** Scrolls a component of the content into view, also in a scroll pane of its own. */
    void scrollTo(Component component) {
        Reveal.show(component);
    }

    /** Decides the size of the page and the scroll bars together, so that none comes and goes. */
    private final class FittingLayout extends ScrollPaneLayout {

        @Override
        public void layoutContainer(Container parent) {
            Insets insets = parent.getInsets();
            int width = parent.getWidth() - insets.left - insets.right;
            int height = parent.getHeight() - insets.top - insets.bottom;
            int barWidth = getVerticalScrollBar().getPreferredSize().width;
            int barHeight = getHorizontalScrollBar().getPreferredSize().height;
            int minimumWidth = Reflow.minimumWidth(content);
            boolean vertical = false;
            boolean horizontal = false;
            // Each bar may make the other one needed; none is taken back.
            for (int pass = 0; pass < 2; pass++) {
                horizontal |= minimumWidth > width - (vertical ? barWidth : 0);
                int pageWidth = Math.max(minimumWidth, width - (vertical ? barWidth : 0));
                vertical |= Reflow.sizeFor(content, pageWidth, true).height > height - (horizontal ? barHeight : 0);
            }
            int visibleWidth = width - (vertical ? barWidth : 0);
            int visibleHeight = height - (horizontal ? barHeight : 0);
            page.size.width = Math.max(minimumWidth, visibleWidth);
            page.size.height = Math.max(Reflow.sizeFor(content, page.size.width, true).height, visibleHeight);
            vsbPolicy = vertical ? VERTICAL_SCROLLBAR_ALWAYS : VERTICAL_SCROLLBAR_NEVER;
            hsbPolicy = horizontal ? HORIZONTAL_SCROLLBAR_ALWAYS : HORIZONTAL_SCROLLBAR_NEVER;
            super.layoutContainer(parent);
        }
    }

    /** Holds the content at the size decided. */
    private static final class Page extends JPanel implements Scrollable {

        private final Dimension size = new Dimension();

        private Page() {
            super(new BorderLayout());
            setOpaque(false);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(size);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return UIScale.scale(16);
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(1, (orientation == javax.swing.SwingConstants.VERTICAL ? visible.height : visible.width) * 9 / 10);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return false;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
