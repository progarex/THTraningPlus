SHELL := /bin/bash
ROOT := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
ANDROID := $(ROOT)apps/android
FLUTTER ?= flutter
DART ?= dart

.PHONY: help platforms dependencies format-check analyze test verify android android-test admin-dependencies admin-verify admin backend-test

help:
	@printf '%s\n' \
	  'Android: JDK 17, Android SDK 35; checked-in Gradle wrapper.' \
	  'make dependencies    Resolve native Android dependencies.' \
	  'make verify          Android lint and JVM unit tests.' \
	  'make android         Build native Kotlin/Compose debug APK.' \
	  'make android-test    Run instrumented tests on an attached emulator/device.' \
	  'make admin-verify    Check the separate Flutter web admin and Dart package.' \
	  'make admin           Build web admin with public Supabase configuration.' \
	  'make backend-test    Run SQL and concurrency tests on a disposable database.'

dependencies:
	cd "$(ANDROID)" && ./gradlew :app:dependencies

analyze:
	cd "$(ANDROID)" && ./gradlew :app:lintDebug

test:
	cd "$(ANDROID)" && ./gradlew :app:testDebugUnitTest

verify:
	cd "$(ANDROID)" && ./gradlew :app:lintDebug :app:testDebugUnitTest

android:
	cd "$(ANDROID)" && ./gradlew :app:assembleDebug

android-test:
	cd "$(ANDROID)" && ./gradlew :app:connectedDebugAndroidTest

# Only the separate administration client still needs a generated Flutter runner.
platforms:
	cd "$(ROOT)" && $(FLUTTER) create --no-pub --platforms=web --org dev.trainingplus --project-name training_admin apps/admin

admin-dependencies:
	cd "$(ROOT)packages/training_domain" && $(DART) pub get
	cd "$(ROOT)apps/admin" && $(FLUTTER) pub get

format-check:
	$(DART) format --output=none --set-exit-if-changed "$(ROOT)packages/training_domain/lib" "$(ROOT)packages/training_domain/test" "$(ROOT)apps/admin/lib" "$(ROOT)apps/admin/test"

admin-verify: format-check
	cd "$(ROOT)packages/training_domain" && $(DART) analyze --fatal-infos && $(DART) test
	cd "$(ROOT)apps/admin" && $(FLUTTER) analyze --fatal-infos && $(FLUTTER) test

admin:
	@test -n "$$SUPABASE_URL" && test -n "$$SUPABASE_ANON_KEY" || \
	  { printf '%s\n' 'Set SUPABASE_URL and the public Supabase anon/publishable key.'; exit 1; }
	cd "$(ROOT)apps/admin" && $(FLUTTER) build web \
	  --dart-define="SUPABASE_URL=$$SUPABASE_URL" \
	  --dart-define="SUPABASE_ANON_KEY=$$SUPABASE_ANON_KEY"

backend-test:
	psql -X -v ON_ERROR_STOP=1 -f "$(ROOT)backend/tests/run.sql"
	bash "$(ROOT)backend/tests/concurrency.sh"
