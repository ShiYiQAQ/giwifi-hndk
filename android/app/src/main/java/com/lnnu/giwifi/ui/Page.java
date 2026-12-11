package com.lnnu.giwifi.ui;

import android.view.View;

import com.lnnu.giwifi.AppState;
import com.lnnu.giwifi.MainActivity;

/** 一个底部标签页：只读状态、只发动作。视图在首次取用时才构建，子类字段已初始化。 */
public abstract class Page {

    protected final MainActivity host;
    protected final AppState state;
    protected final Palette palette;
    private View root;

    protected Page(MainActivity host) {
        this.host = host;
        this.state = AppState.get(host);
        this.palette = host.palette();
    }

    protected abstract View build();

    public View view() {
        if (root == null) root = build();
        return root;
    }

    /** 状态变化时刷新文案与颜色。 */
    public void refresh() {
    }
}
