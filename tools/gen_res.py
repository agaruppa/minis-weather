#!/usr/bin/env python3
"""Пишет XML-ресурсы приложения Minis Weather (colors, styles, drawables, layouts)."""
import os

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "res")

FILES = {}

FILES["values/colors.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <!-- цвета виджета -->
    <color name="widget_text_light">#ffffffff</color>
    <color name="widget_text_dark">#ff14121a</color>

    <!-- M3-подобная палитра экранов (светлая тема); экраны погоды красятся кодом -->
    <color name="surface">#fffbfe</color>
    <color name="surface_container">#f3edf7</color>
    <color name="surface_container_high">#e8e2ec</color>
    <color name="on_surface">#1c1b1f</color>
    <color name="on_surface_variant">#49454f</color>
    <color name="outline">#79747e</color>
    <color name="outline_variant">#cac4d0</color>
    <color name="primary">#6750a4</color>
    <color name="on_primary">#ffffff</color>
    <color name="primary_container">#eaddff</color>
    <color name="on_primary_container">#21005d</color>
    <color name="secondary_container">#e8def8</color>
    <color name="on_secondary_container">#1d192b</color>
    <color name="error">#b3261e</color>
    <color name="ripple">#336750a4</color>
    <color name="scrim">#99000000</color>

    <!-- предупреждения -->
    <color name="sev_warning">#ffe53935</color>
    <color name="sev_watch">#fffb8c00</color>
    <color name="sev_statement">#fffdd835</color>

    <!-- иконка (цвет фона из набора владельца icons-v2, minis-weather-bg.txt = #DDBD91) -->
    <color name="ic_launcher_background">#ffddbd91</color>
</resources>
"""

FILES["values-night/colors.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="surface">#141218</color>
    <color name="surface_container">#211f26</color>
    <color name="surface_container_high">#2b2930</color>
    <color name="on_surface">#e6e0e9</color>
    <color name="on_surface_variant">#cac4d0</color>
    <color name="outline">#938f99</color>
    <color name="outline_variant">#49454f</color>
    <color name="primary">#d0bcff</color>
    <color name="on_primary">#381e72</color>
    <color name="primary_container">#4f378b</color>
    <color name="on_primary_container">#eaddff</color>
    <color name="secondary_container">#4a4458</color>
    <color name="on_secondary_container">#e8def8</color>
    <color name="error">#f2b8b5</color>
    <color name="ripple">#33d0bcff</color>
</resources>
"""

FILES["values/dimens.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <dimen name="page_padding">16dp</dimen>
    <dimen name="card_padding">16dp</dimen>
    <dimen name="card_gap">12dp</dimen>
    <dimen name="card_radius">16dp</dimen>
    <dimen name="row_min_height">56dp</dimen>
    <dimen name="icon_size">20dp</dimen>
</resources>
"""

FILES["values/styles.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="AppThemeBase" parent="@android:style/Theme.DeviceDefault.DayNight">
        <item name="android:windowBackground">@color/surface</item>
        <item name="android:windowNoTitle">true</item>
        <item name="android:windowActionBar">false</item>
        <item name="android:statusBarColor">@color/surface</item>
        <item name="android:navigationBarColor">@color/surface</item>
        <item name="android:windowLightStatusBar">true</item>
        <item name="android:colorAccent">@color/primary</item>
        <item name="android:colorControlActivated">@color/primary</item>
        <item name="android:colorControlHighlight">@color/ripple</item>
        <item name="android:colorPrimary">@color/primary</item>
        <item name="android:colorBackground">@color/surface</item>
        <item name="android:textColorPrimary">@color/on_surface</item>
        <item name="android:textColorSecondary">@color/on_surface_variant</item>
        <item name="android:textColorHint">@color/on_surface_variant</item>
        <item name="android:windowContentTransitions">false</item>
    </style>

    <style name="AppTheme" parent="@style/AppThemeBase"/>

    <style name="Text.TitleLarge" parent="@android:style/TextAppearance.Material">
        <item name="android:textSize">22sp</item>
        <item name="android:textColor">@color/on_surface</item>
        <item name="android:fontFamily">sans-serif-medium</item>
    </style>

    <style name="Text.SectionTitle" parent="@android:style/TextAppearance.Material">
        <item name="android:textSize">14sp</item>
        <item name="android:textColor">@color/on_surface_variant</item>
        <item name="android:fontFamily">sans-serif-medium</item>
        <item name="android:letterSpacing">0.04</item>
    </style>

    <style name="Text.BodyMedium" parent="@android:style/TextAppearance.Material">
        <item name="android:textSize">15sp</item>
        <item name="android:textColor">@color/on_surface</item>
    </style>

    <style name="Text.LabelMedium" parent="@android:style/TextAppearance.Material">
        <item name="android:textSize">12sp</item>
        <item name="android:textColor">@color/on_surface_variant</item>
    </style>

    <style name="Text.LabelMediumPrimary" parent="@android:style/TextAppearance.Material">
        <item name="android:textSize">13sp</item>
        <item name="android:textColor">@color/primary</item>
    </style>

    <style name="Text.LabelSmall" parent="@android:style/TextAppearance.Material">
        <item name="android:textSize">11sp</item>
        <item name="android:textColor">@color/on_surface_variant</item>
    </style>

    <style name="Text.TextButton" parent="@android:style/TextAppearance.Material">
        <item name="android:textSize">14sp</item>
        <item name="android:textColor">@color/primary</item>
        <item name="android:textAllCaps">false</item>
    </style>
</resources>
"""

FILES["drawable/bg_card.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <corners android:radius="16dp"/>
    <solid android:color="@color/surface_container"/>
    <stroke android:width="1dp" android:color="@color/outline_variant"/>
</shape>
"""

FILES["drawable/bg_row_ripple.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<ripple xmlns:android="http://schemas.android.com/apk/res/android"
    android:color="@color/ripple">
    <item android:id="@android:id/mask">
        <shape android:shape="rectangle">
            <corners android:radius="12dp"/>
            <solid android:color="#ffffffff"/>
        </shape>
    </item>
</ripple>
"""

FILES["drawable/bg_button_ripple.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<ripple xmlns:android="http://schemas.android.com/apk/res/android"
    android:color="@color/ripple">
    <item android:id="@android:id/mask">
        <shape android:shape="rectangle">
            <corners android:radius="999dp"/>
            <solid android:color="#ffffffff"/>
        </shape>
    </item>
</ripple>
"""

FILES["drawable/bg_dialog.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <corners android:radius="28dp"/>
    <solid android:color="@color/surface_container_high"/>
    <stroke android:width="1dp" android:color="@color/outline_variant"/>
</shape>
"""

FILES["drawable/bg_preview.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <corners android:radius="12dp"/>
    <solid android:color="@color/surface_container_high"/>
    <stroke android:width="1dp" android:color="@color/outline_variant"/>
</shape>
"""

FILES["drawable/ic_launcher_background.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="@color/ic_launcher_background"/>
</shape>
"""

_ADAPTIVE = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
    <monochrome android:drawable="@mipmap/ic_launcher_mono"/>
</adaptive-icon>
"""

FILES["mipmap-anydpi-v26/ic_launcher.xml"] = _ADAPTIVE
FILES["mipmap-anydpi-v26/ic_launcher_round.xml"] = _ADAPTIVE

FILES["xml/widget_info.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:minWidth="250dp"
    android:minHeight="56dp"
    android:updatePeriodMillis="1800000"
    android:initialLayout="@layout/widget_weather"
    android:resizeMode="vertical|horizontal"
    android:minResizeWidth="180dp"
    android:minResizeHeight="40dp"
    android:widgetCategory="home_screen"/>
"""

FILES["layout/widget_weather.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/root"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:gravity="top"
    android:orientation="horizontal"
    android:paddingStart="8dp"
    android:paddingLeft="8dp"
    android:paddingTop="2dp"
    android:paddingEnd="2dp"
    android:paddingRight="2dp"
    android:paddingBottom="2dp">

    <ImageView
        android:id="@+id/conditionIcon"
        android:layout_width="18dp"
        android:layout_height="18dp"
        android:layout_marginTop="1dp"
        android:layout_marginEnd="3dp"
        android:layout_marginRight="3dp"
        android:contentDescription="@string/field_cond"
        android:scaleType="fitCenter"
        android:src="@drawable/cond_cloud"
        android:visibility="gone"/>

    <ImageView
        android:id="@+id/alertIcon"
        android:layout_width="18dp"
        android:layout_height="18dp"
        android:layout_marginTop="1dp"
        android:layout_marginEnd="3dp"
        android:layout_marginRight="3dp"
        android:contentDescription="@string/alert_title"
        android:scaleType="fitCenter"
        android:src="@drawable/ic_alert_warning"
        android:visibility="gone"/>

    <TextView
        android:id="@+id/line"
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_weight="1"
        android:ellipsize="end"
        android:includeFontPadding="false"
        android:lineSpacingExtra="1dp"
        android:maxLines="2"
        android:text="@string/app_name"
        android:textColor="@color/widget_text_light"
        android:textSize="15sp"/>

    <TextView
        android:id="@+id/gear"
        android:layout_width="24dp"
        android:layout_height="match_parent"
        android:text=""/>
</LinearLayout>
"""

FILES["layout/activity_main.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/root"
    android:layout_width="match_parent"
    android:layout_height="match_parent">

    <ScrollView
        android:id="@+id/scroll"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:fillViewport="true"
        android:scrollbars="none">

        <LinearLayout
            android:id="@+id/content"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:paddingStart="16dp"
            android:paddingLeft="16dp"
            android:paddingTop="12dp"
            android:paddingEnd="16dp"
            android:paddingRight="16dp"
            android:paddingBottom="96dp"/>
    </ScrollView>

    <LinearLayout
        android:id="@+id/tabbar"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_gravity="bottom"
        android:background="@drawable/bg_card"
        android:orientation="horizontal"
        android:padding="4dp">

        <TextView
            android:id="@+id/tabWeather"
            style="@style/Text.LabelMediumPrimary"
            android:layout_width="0dp"
            android:layout_height="48dp"
            android:layout_weight="1"
            android:background="@drawable/bg_tab"
            android:clickable="true"
            android:focusable="true"
            android:gravity="center"
            android:minHeight="48dp"
            android:minWidth="48dp"
            android:text="@string/tab_weather"/>

        <TextView
            android:id="@+id/tabMap"
            style="@style/Text.LabelMediumPrimary"
            android:layout_width="0dp"
            android:layout_height="48dp"
            android:layout_weight="1"
            android:layout_marginStart="4dp"
            android:layout_marginLeft="4dp"
            android:background="@drawable/bg_tab"
            android:clickable="true"
            android:focusable="true"
            android:gravity="center"
            android:minHeight="48dp"
            android:minWidth="48dp"
            android:text="@string/tab_map"/>

        <TextView
            android:id="@+id/tabSettings"
            style="@style/Text.LabelMediumPrimary"
            android:layout_width="0dp"
            android:layout_height="48dp"
            android:layout_weight="1"
            android:layout_marginStart="4dp"
            android:layout_marginLeft="4dp"
            android:background="@drawable/bg_tab"
            android:clickable="true"
            android:focusable="true"
            android:gravity="center"
            android:minHeight="48dp"
            android:minWidth="48dp"
            android:text="@string/tab_settings"/>
    </LinearLayout>
</FrameLayout>
"""

FILES["layout/activity_map.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical">

    <TextView
        android:id="@+id/mapStatus"
        style="@style/Text.LabelMedium"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:background="@color/surface_container"
        android:paddingStart="16dp"
        android:paddingLeft="16dp"
        android:paddingTop="8dp"
        android:paddingEnd="16dp"
        android:paddingRight="16dp"
        android:paddingBottom="8dp"
        android:text="@string/map_loading"/>

    <WebView
        android:id="@+id/web"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"/>

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:background="@color/surface_container"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:padding="4dp">

        <TextView
            android:id="@+id/btnRadar"
            style="@style/Text.TextButton"
            android:layout_width="wrap_content"
            android:layout_height="48dp"
            android:background="@drawable/bg_button_ripple"
            android:gravity="center"
            android:paddingStart="12dp"
            android:paddingLeft="12dp"
            android:paddingEnd="12dp"
            android:paddingRight="12dp"
            android:text="@string/map_radar_refresh"/>

        <TextView
            android:id="@+id/btnPlay"
            style="@style/Text.TextButton"
            android:layout_width="44dp"
            android:layout_height="48dp"
            android:background="@drawable/bg_button_ripple"
            android:gravity="center"
            android:text="@string/map_pause"/>

        <TextView
            android:id="@+id/frameLabel"
            style="@style/Text.LabelMedium"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:gravity="center"
            android:text="@string/unknown"/>

        <TextView
            android:id="@+id/btnBack"
            style="@style/Text.TextButton"
            android:layout_width="wrap_content"
            android:layout_height="48dp"
            android:background="@drawable/bg_button_ripple"
            android:gravity="center"
            android:paddingStart="12dp"
            android:paddingLeft="12dp"
            android:paddingEnd="12dp"
            android:paddingRight="12dp"
            android:text="@string/back"/>
    </LinearLayout>
</LinearLayout>
"""

FILES["layout/activity_alert.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface"
    android:orientation="vertical">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:paddingStart="16dp"
        android:paddingLeft="16dp"
        android:paddingTop="12dp"
        android:paddingEnd="8dp"
        android:paddingRight="8dp"
        android:paddingBottom="4dp">

        <TextView
            android:id="@+id/alertTitle"
            style="@style/Text.TitleLarge"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:text="@string/alert_title"/>

        <TextView
            android:id="@+id/alertClose"
            style="@style/Text.TextButton"
            android:layout_width="wrap_content"
            android:layout_height="48dp"
            android:background="@drawable/bg_button_ripple"
            android:gravity="center"
            android:paddingStart="14dp"
            android:paddingLeft="14dp"
            android:paddingEnd="14dp"
            android:paddingRight="14dp"
            android:text="@string/alert_close"/>
    </LinearLayout>

    <ScrollView
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:scrollbars="none">

        <LinearLayout
            android:id="@+id/alertContent"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:paddingStart="16dp"
            android:paddingLeft="16dp"
            android:paddingTop="8dp"
            android:paddingEnd="16dp"
            android:paddingRight="16dp"
            android:paddingBottom="32dp"/>
    </ScrollView>
</LinearLayout>
"""

FILES["layout/activity_city.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface"
    android:orientation="vertical">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:paddingStart="16dp"
        android:paddingLeft="16dp"
        android:paddingTop="12dp"
        android:paddingEnd="8dp"
        android:paddingRight="8dp">

        <TextView
            style="@style/Text.TitleLarge"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:text="@string/city_picker_title"/>

        <TextView
            android:id="@+id/cityBack"
            style="@style/Text.TextButton"
            android:layout_width="wrap_content"
            android:layout_height="48dp"
            android:background="@drawable/bg_button_ripple"
            android:gravity="center"
            android:paddingStart="14dp"
            android:paddingLeft="14dp"
            android:paddingEnd="14dp"
            android:paddingRight="14dp"
            android:text="@string/back"/>
    </LinearLayout>

    <EditText
        android:id="@+id/citySearch"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginStart="16dp"
        android:layout_marginLeft="16dp"
        android:layout_marginTop="8dp"
        android:layout_marginEnd="16dp"
        android:layout_marginRight="16dp"
        android:background="@drawable/bg_preview"
        android:hint="@string/city_search_hint"
        android:imeOptions="actionSearch"
        android:inputType="text"
        android:padding="14dp"
        android:singleLine="true"
        android:textSize="16sp"/>

    <ScrollView
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:scrollbars="none">

        <LinearLayout
            android:id="@+id/cityContent"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:paddingStart="16dp"
            android:paddingLeft="16dp"
            android:paddingTop="8dp"
            android:paddingEnd="16dp"
            android:paddingRight="16dp"
            android:paddingBottom="32dp"/>
    </ScrollView>
</LinearLayout>
"""

FILES["layout/item_row_switch.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:background="@drawable/bg_row_ripple"
    android:gravity="center_vertical"
    android:minHeight="56dp"
    android:orientation="horizontal"
    android:paddingStart="12dp"
    android:paddingLeft="12dp"
    android:paddingEnd="4dp"
    android:paddingRight="4dp">

    <TextView
        android:id="@+id/rowTitle"
        style="@style/Text.BodyMedium"
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_weight="1"/>

    <TextView
        android:id="@+id/rowValue"
        style="@style/Text.LabelMedium"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_marginStart="8dp"
        android:layout_marginLeft="8dp"
        android:ellipsize="end"
        android:gravity="end"
        android:maxLines="1"
        android:maxWidth="132dp"/>

    <com.minis.weather.ui.M3Switch
        android:id="@+id/rowSwitch"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"/>
</LinearLayout>
"""

FILES["layout/item_row_nav.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:background="@drawable/bg_row_ripple"
    android:gravity="center_vertical"
    android:minHeight="56dp"
    android:orientation="horizontal"
    android:paddingStart="12dp"
    android:paddingLeft="12dp"
    android:paddingEnd="12dp"
    android:paddingRight="12dp">

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_weight="1"
        android:orientation="vertical">

        <TextView
            android:id="@+id/rowTitle"
            style="@style/Text.BodyMedium"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"/>

        <TextView
            android:id="@+id/rowSubtitle"
            style="@style/Text.LabelMedium"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginTop="2dp"
            android:visibility="gone"/>
    </LinearLayout>

    <TextView
        android:id="@+id/rowValue"
        style="@style/Text.LabelMedium"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_marginStart="8dp"
        android:layout_marginLeft="8dp"
        android:ellipsize="end"
        android:maxLines="1"/>
</LinearLayout>
"""

FILES["layout/item_slider.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical"
    android:paddingStart="12dp"
    android:paddingLeft="12dp"
    android:paddingTop="10dp"
    android:paddingEnd="12dp"
    android:paddingRight="12dp"
    android:paddingBottom="4dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal">

        <TextView
            android:id="@+id/sliderTitle"
            style="@style/Text.BodyMedium"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"/>

        <TextView
            android:id="@+id/sliderValue"
            style="@style/Text.LabelMediumPrimary"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginStart="8dp"
            android:layout_marginLeft="8dp"/>
    </LinearLayout>

    <com.minis.weather.ui.M3Slider
        android:id="@+id/slider"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"/>

    <TextView
        android:id="@+id/sliderHint"
        style="@style/Text.LabelSmall"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"/>
</LinearLayout>
"""

FILES["layout/activity_settings.xml"] = """<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/scroll"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/surface"
    android:fillViewport="true"
    android:scrollbars="none">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:paddingStart="16dp"
        android:paddingLeft="16dp"
        android:paddingTop="12dp"
        android:paddingEnd="16dp"
        android:paddingRight="16dp"
        android:paddingBottom="32dp">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:gravity="center_vertical"
            android:orientation="horizontal">

            <LinearLayout
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:orientation="vertical">

                <TextView
                    style="@style/Text.TitleLarge"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="@string/settings_title"/>

                <TextView
                    android:id="@+id/versionLabel"
                    style="@style/Text.LabelMedium"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="2dp"
                    android:text="@string/app_name"/>
            </LinearLayout>

            <TextView
                android:id="@+id/backButton"
                style="@style/Text.TextButton"
                android:layout_width="wrap_content"
                android:layout_height="48dp"
                android:background="@drawable/bg_button_ripple"
                android:gravity="center"
                android:paddingStart="14dp"
                android:paddingLeft="14dp"
                android:paddingEnd="14dp"
                android:paddingRight="14dp"
                android:text="@string/back"/>
        </LinearLayout>

        <LinearLayout
            android:id="@+id/previewCard"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="12dp"
            android:background="@drawable/bg_card"
            android:orientation="vertical"
            android:padding="16dp">

            <TextView
                style="@style/Text.SectionTitle"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="@string/widget_preview"/>

            <FrameLayout
                android:id="@+id/previewBox"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="10dp"
                android:background="@drawable/bg_preview"
                android:paddingStart="8dp"
                android:paddingLeft="8dp"
                android:paddingTop="10dp"
                android:paddingEnd="8dp"
                android:paddingRight="8dp"
                android:paddingBottom="10dp"/>
        </LinearLayout>

        <LinearLayout
            android:id="@+id/sections"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"/>
    </LinearLayout>
</ScrollView>
"""


def main():
    n = 0
    for rel, body in FILES.items():
        path = os.path.join(RES, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            f.write(body)
        n += 1
    print("res files written:", n)


if __name__ == "__main__":
    main()
