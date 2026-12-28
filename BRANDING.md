**English** | [Русский](#ru)

# Powered by KiT Engine

A guide to Sections 3–4 of the [draft license](LICENSE). In case of any discrepancy, the approved license prevails.

At the root of the application window, wrap the menu or game screen in KitStartup.

```kotlin
import com.witerius.kit.engine.branding.KitStartup

// Inside a @Composable
KitStartup {
    GameScreen()
}
```

The standard static splash screen shows KiT and the text "Powered by KiT Engine" for 2.5 seconds. The game is created after the splash screen. Call the component once at the application root so that it does not restart when navigating between screens.

You can use KitSplashScreen() for your own loading screen. The calling code controls the timing. Ensure at least 2 seconds of uninterrupted visible display. Take loading, window minimizing and interface overlays into account.

KitStartup(showSplash = false) is available for internal builds. Skipping the splash screen in public builds requires written permission. There is no technical key check.

Include the license text and third-party component notices in your distribution. The mascot may be used in engine demos. Using the cat as a character in your own game requires separate approval. The contact for written permissions is given at the beginning of the license.

---

<a id="ru"></a>

[English](#powered-by-kit-engine) | **Русский**

# Powered by KiT Engine

Памятка к разделам 3–4 [проекта лицензии](LICENSE). При расхождениях следует руководствоваться утверждённой лицензией.

В корне окна приложения оберните меню или игровой экран в KitStartup.

```kotlin
import com.witerius.kit.engine.branding.KitStartup

// Внутри @Composable
KitStartup {
    GameScreen()
}
```

Стандартная статичная заставка показывает KiT и надпись «Powered by KiT Engine» в течение 2,5 секунды. Игра создаётся после заставки. Вызывайте компонент один раз в корне приложения, чтобы он не перезапускался при переходах между экранами.

Для своего экрана загрузки можно использовать KitSplashScreen(). Время контролирует вызывающая сторона. Обеспечьте как минимум 2 секунды непрерывного видимого показа. Учитывайте загрузку, сворачивание окна и наложения интерфейса.

Для внутренних сборок доступен KitStartup(showSplash = false). В публичных сборках пропуск требует письменного разрешения. Технической проверки ключей нет.

В поставку добавьте текст лицензии и уведомления о сторонних компонентах. Маскот можно использовать в демо движка. Отдельно согласуйте использование кота в качестве героя собственной игры. Контакт для письменных разрешений указан в начале лицензии.
