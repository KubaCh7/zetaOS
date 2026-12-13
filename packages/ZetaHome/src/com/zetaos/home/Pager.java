package com.zetaos.home;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.OverScroller;

/** Home pages side by side: drag left or right, lets go on the nearest page. */
final class Pager extends ViewGroup {
    interface Listener { void onPage(int page); }

    private final OverScroller scroller;
    private final int slop, minFling;
    private VelocityTracker velocity;
    private float downX, downY, lastX;
    private boolean dragging;
    private int page;
    private Listener listener;

    Pager(Context c) {
        super(c);
        scroller = new OverScroller(c, new android.view.animation.DecelerateInterpolator(2.2f));
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity() * 4;
    }

    void setListener(Listener l) { listener = l; }
    int page() { return page; }

    void goTo(int p, boolean animate) {
        p = Math.max(0, Math.min(getChildCount() - 1, p));
        int target = p * getWidth();
        if (animate) {
            scroller.forceFinished(true);
            scroller.startScroll(getScrollX(), 0, target - getScrollX(), 0, 320);
            postInvalidateOnAnimation();
        } else {
            scroller.forceFinished(true); // or a running settle would drag the page back
            scrollTo(target, 0);
        }
        if (p != page) {
            page = p;
            if (listener != null) listener.onPage(p);
        }
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * w, 0, (i + 1) * w, b - t);
        }
        if (changed) {
            scroller.forceFinished(true);
            scrollTo(page * w, 0);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                downY = e.getY();
                dragging = !scroller.isFinished();
                track(e);
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
                if (getChildCount() > 1 && dx > slop && dx > dy * 1.2f) {
                    dragging = true;
                    lastX = e.getX();
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                track(e);
                break;
            default:
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        track(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                downX = lastX = e.getX();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (getChildCount() < 2) return true;
                float d = lastX - e.getX();
                lastX = e.getX();
                int max = (getChildCount() - 1) * getWidth();
                float x = getScrollX() + d;
                if (x < 0 || x > max) x = getScrollX() + d * 0.35f; // rubber band at the ends
                scrollTo(Math.round(x), 0);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                velocity.computeCurrentVelocity(1000);
                float vx = velocity.getXVelocity();
                int target = Math.round(getScrollX() / (float) Math.max(1, getWidth()));
                if (vx < -minFling) target = page + 1;
                else if (vx > minFling) target = page - 1;
                dragging = false;
                velocity.recycle();
                velocity = null;
                goTo(target, true);
                return true;
            }
            default:
                return true;
        }
    }

    private void track(MotionEvent e) {
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        }
    }
}
