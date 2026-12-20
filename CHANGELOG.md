## 1.2.6

* Fix USB printer initialization when targeting Android 14+, and keep Bluetooth working if it fails (credit: https://github.com/yash-vrundaz)
* Fix crash when the plugin is detached before an activity was attached (credit: https://github.com/Bang-ukpc)
* Fix USB permission result on Android 12+ (credit: https://github.com/nphuoc1625)
* Report failed Bluetooth connections and writes instead of hanging or returning success, and fix a crash when Bluetooth permission is missing (credit: https://github.com/AppTinda)
* Return false from USB printing on Android when the printer could not be opened (credit: https://github.com/tgarm)

## 1.2.5

* Fix Android compile error with newer Android SDKs, where the Bluetooth LE scanner is nullable (smart cast to 'BluetoothLeScanner' is impossible)

## 1.2.4

* Relax rxdart version to allow library usage in FlutterFlow app builder

## 1.2.3

* Add namespace in build.gradle to be compatible with Gradle 8 (credit: https://github.com/tgarm)
* Fix some errors in Android library (credit: https://github.com/tgarm)
* Update rxdart minor version (credit: https://github.com/ivankasalo)
* Fix windows build (credit: https://github.com/sedess)

## 1.2.2

* Fix incorrect ActivityAware lifecycle hooks
* Fix issue in PendingIntent for Android 14+

## 1.2.1

* Attempt to fix initialized error

## 1.1.0

* Toast msgs english locale default

## 1.0.12

* Resolve minor bug [Android] 12

## 1.0.11

* Resolve minor bug dependecies

## 1.0.10

* Now android supports targetSdkVersion 31

## 1.0.9

* Resolve minor bug [Android] connection

## 1.0.8

* Resolve minor bug [Android] connection

## 1.0.6

* Resolve minor bug [Android] connection

## 1.0.6

* Resolve minor bug windows printer

## 1.0.5

* Get current status bt

## 1.0.4

* Solved Bug windows: USB

## 1.0.3

* Bug android notify events: Bluetooth 

## 1.0.2

* Bug android connection interface: USB 

## 1.0.1

* How to use it.

## 1.0.0

* Initial release.
