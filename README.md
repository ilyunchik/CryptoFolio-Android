# CryptoFolio для Android

Локальный трекер публичных адресов. Kotlin, Jetpack Compose, ViewModel, Room. Android 8.0 и новее. [Скачать APK](https://github.com/ilyunchik/CryptoFolio-Android/releases/latest) · [Сервер и Docker Compose](https://github.com/ilyunchik/CryptoFolio-Backend)

[Макеты шести будущих экранов в Figma](https://www.figma.com/design/5jVaTfUam9Y48vD0EAyKvT/CryptoFolio?node-id=1-2) — выбор валюты, сканирование QR-кода, фильтры, структура портфеля, история и уведомления о цене. Эти функции пока не входят в APK.

## Запуск

1. На компьютере запустите сервер по инструкции во втором репозитории. Проверьте http://127.0.0.1:8000/health. Приложению нужен сервер и доступ сервера в интернет.
2. Установите учебный debug APK из Releases либо откройте этот проект в Android Studio с SDK 37 и запустите app. Команда сборки в Windows — `.\gradlew.bat assembleDebug`.
3. Для эмулятора или телефона с отладкой USB выполните на ПК adb reverse tcp:8000 tcp:8000. Адрес по умолчанию — http://127.0.0.1:8000. После переподключения повторите команду. Для внешнего сервера укажите HTTPS-адрес.
4. Нажмите «Добавить кошелёк», вставьте публичный адрес и сохраните. Для проверки можно взять адрес генезис-блока Bitcoin `1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa`. Для EVM подходит публичный адрес `0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045`.
5. Откройте «Портфель», нажмите строку актива для перехода на экран графика и выбора периода. Во вкладке «Кошельки» нажмите карточку для изменения названия или удаления. Повторное добавление того же адреса обновляет запись.

## Что учитывается

BTC одного адреса, ETH и BNB двух сетей для одного адреса 0x, SOL, поддерживаемые контракты USDT и USDC (в BSC — Binance-Peg). Другие токены исключены. Изменение за сутки относится к курсу, а не к доходности портфеля. Данные могут задерживаться. При недоступности узла часть суммы может быть неизвестна.

Адреса хранятся в локальной базе Room и передаются выбранному серверу и провайдерам узлов. Используйте только публичные адреса. Приложение не подписывает транзакции и не требует ключей или seed-фразы.


## Примеры для проверки

На вкладке «Кошельки» нажмите «Попробовать деморежим». Для пустого списка кнопка есть и на главной. Демо запрашивает реальные балансы Bitcoin Genesis, vitalik.eth и Wintermute. Оно работает в памяти, личные записи остаются в Room. Нажмите «Выйти», чтобы вернуться к своему списку. Используйте значок глаза возле суммы, чтобы скрыть количества и оценки.

| Метка обозревателя | Сети проверки | Публичный адрес для копирования |
| --- | --- | --- |
| [Bitcoin Genesis](https://blockstream.info/address/1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa) | Bitcoin | `1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa` |
| [vitalik.eth](https://etherscan.io/address/0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045) | Ethereum + BSC | `0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045` |
| [Binance 7](https://etherscan.io/address/0xbe0eb53f46cd790cd13851d5eff43d12404d33e8) | Ethereum + BSC | `0xbe0eb53f46cd790cd13851d5eff43d12404d33e8` |
| [Binance 14](https://etherscan.io/address/0x28C6c06298d514Db089934071355E5743bf21d60) | Ethereum + BSC | `0x28C6c06298d514Db089934071355E5743bf21d60` |
| [Binance 2](https://solscan.io/account/5tzFkiKscXHK5ZXCGbXZxdw7gTjjD1mBwuoFbhUvuAi9) | Solana | `5tzFkiKscXHK5ZXCGbXZxdw7gTjjD1mBwuoFbhUvuAi9` |
| [Wintermute](https://solscan.io/account/44P5Ct5JkPz76Rs2K6juC65zXMpFRDrHatxcASJ4Dyra) | Solana | `44P5Ct5JkPz76Rs2K6juC65zXMpFRDrHatxcASJ4Dyra` |

Названия соответствуют публичным меткам [Etherscan](https://etherscan.io/) и [Solscan](https://solscan.io/data-intelligence). Метка в одной сети не подтверждает владельца в другой. Состав и оценка позиций меняются, это не полные портфели компаний. Для проверки группировки USDT и USDC по двум сетям удобно взять vitalik.eth. Переводы для проверки не нужны.

## Графики

На экране монеты доступны час, четыре часа, сутки, неделя, 30 и 365 дней. Удерживайте линию и двигайте палец, чтобы прочитать значение выбранной свечи Kraken и разницу относительно первой точки периода. Время локальное, указано начало свечи. Последняя свеча ещё может измениться. Курс на главном экране берётся преимущественно из CoinGecko и может отличаться от биржевой котировки. Для графиков нужен актуальный сервер из ветки main.

Значки активов — [Cryptocurrency Icons](https://github.com/spothq/cryptocurrency-icons), набор 128/color.

