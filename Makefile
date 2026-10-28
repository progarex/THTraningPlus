SHELL := /bin/bash
ROOT := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
ANDROID := $(ROOT)apps/android

.PHONY: help dependencies analyze test verify android android-test

help:
	@printf '%s\n' \
	  'Android: JDK 17, Android SDK 36; checked-in Gradle wrapper.' \
	  'make dependencies    Resolve native Android dependencies.' \
	  'make analyze         Android debug lint.' \
	  'make test            Android/JVM unit tests.' \
	  'make verify          Lint, unit tests, detekt and ktlint.' \
	  'make android         Build the native debug APK.' \
	  'make android-test    Device tests on a disposable emulator/device.' \
	  'Windows: run gradlew.bat directly from apps\android.' \
	  'Signed releases: manual protected Android release workflow.'

dependencies:
	cd "$(ANDROID)" && ./gradlew :app:dependencies

analyze:
	cd "$(ANDROID)" && ./gradlew lintDebug

test:
	cd "$(ANDROID)" && ./gradlew testDebugUnitTest :core:domain:test :core:model:test

verify:
	cd "$(ANDROID)" && ./gradlew lintDebug testDebugUnitTest :core:domain:test :core:model:test :app:detekt ktlintCheck

android:
	cd "$(ANDROID)" && ./gradlew :app:assembleDebug

android-test:
	cd "$(ANDROID)" && ./gradlew :core:database:connectedDebugAndroidTest :app:connectedDebugAndroidTest :feature:share:connectedDebugAndroidTest
