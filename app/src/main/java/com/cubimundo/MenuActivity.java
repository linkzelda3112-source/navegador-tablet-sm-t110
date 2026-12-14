package com.cubimundo;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class MenuActivity extends Activity implements MenuView.Pick {
    private MenuView view;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.fullscreen(this);
        view = new MenuView(this, new Profile(this), this);
        setContentView(view);
    }

    @Override
    protected void onResume() {
        super.onResume();
        view.invalidate();
    }

    @Override
    public void pick(int what) {
        if (what == 3) startActivity(new Intent(this, AvatarActivity.class));
        else startActivity(new Intent(this, PlayActivity.class).putExtra(PlayActivity.WORLD, what));
    }
}
