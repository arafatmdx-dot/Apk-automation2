package com.arafat.multimuse;

import android.app.Activity;

abstract class BaseActivity extends Activity {
    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
