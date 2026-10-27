(function () {
  var supported = ["en", "es", "ca", "it", "fr"];
  var preferred = (navigator.languages && navigator.languages.length ? navigator.languages : [navigator.language || "en"]);
  for (var i = 0; i < preferred.length; i++) {
    var code = String(preferred[i]).toLowerCase().split("-")[0];
    if (supported.indexOf(code) !== -1) {
      window.location.replace("/" + code + "/");
      return;
    }
  }
  window.location.replace("/en/");
})();
