import 'package:flutter_test/flutter_test.dart';

import '../tool/check_local.dart';

void main() {
  test(
    'domain formats, actuals, backups and atomic Drift persistence',
    verifyLocal,
  );
}
