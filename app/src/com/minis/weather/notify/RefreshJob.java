package com.minis.weather.notify;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;

import com.minis.weather.App;
import com.minis.weather.data.Fetchers;
import com.minis.weather.data.Models;
import com.minis.weather.data.Store;
import com.minis.weather.widget.WeatherWidget;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Фоновое обновление через JobScheduler: виджет + проверка «скоро дождь».
 * Три сетевых запроса (прогноз, предупреждения, AQHI) идут ПАРАЛЛЕЛЬНО на общем пуле
 * приложения; поток JobService не блокируется — когда последний запрос завершился,
 * обновляем виджет и вызываем jobFinished.
 */
public class RefreshJob extends JobService {

    private static final int TASKS = 4;
    private volatile boolean stopped;

    @Override
    public boolean onStartJob(final JobParameters params) {
        stopped = false;
        final Context app = getApplicationContext();
        final Store store = new Store(app);
        final Models.City city = store.activeCity();
        if (city == null) {
            jobFinished(params, false);
            return false;
        }
        final AtomicInteger left = new AtomicInteger(TASKS);
        final AtomicReference<Models.Forecast> rf = new AtomicReference<Models.Forecast>();
        final AtomicReference<Models.Alerts> ra = new AtomicReference<Models.Alerts>();
        final AtomicReference<Models.Aqhi> rq = new AtomicReference<Models.Aqhi>();

        final Runnable finish = new Runnable() {
            @Override
            public void run() {
                if (left.decrementAndGet() > 0) return;
                if (stopped) return;
                try {
                    WeatherWidget.updateAll(app, rf.get(), ra.get(), rq.get());
                } catch (RuntimeException e) {
                    // сеть недоступна — виджет остаётся на кэше
                } finally {
                    if (!stopped) jobFinished(params, false);
                }
            }
        };

        // Проверка осадков идёт ПАРАЛЛЕЛЬНО и с force=true: медленный ECCC (alerts/aqhi)
        // или ошибка рендера виджета больше не могут заблокировать уведомление об осадках.
        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!stopped) RainNotifier.check(app, store, city, true);
                } catch (RuntimeException ignored) {
                } finally {
                    finish.run();
                }
            }
        });
        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!stopped) rf.set(Fetchers.forecast(store, city, true));
                } catch (RuntimeException ignored) {
                } finally {
                    finish.run();
                }
            }
        });
        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!stopped) ra.set(Fetchers.alerts(store, city, true));
                } catch (RuntimeException ignored) {
                } finally {
                    finish.run();
                }
            }
        });
        App.pool().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!stopped) rq.set(Fetchers.aqhi(store, city, true));
                } catch (RuntimeException ignored) {
                } finally {
                    finish.run();
                }
            }
        });
        return true; // работа продолжается в фоне
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        stopped = true;
        return true; // система прервала — пусть перезапустит по расписанию
    }
}
