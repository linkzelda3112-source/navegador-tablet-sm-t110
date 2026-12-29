package com.motor3d.demo;

import com.motor3d.engine.GameActivity;
import com.motor3d.engine.Scene;

public class DemoActivity extends GameActivity {
    @Override protected Scene createScene() { return new CoinScene(); }
}
