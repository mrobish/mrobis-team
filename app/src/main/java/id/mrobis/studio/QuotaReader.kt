package id.mrobis.studio

/**
 * Pembaca kuota pasif.
 *
 * Skrip dipasang sebelum skrip halaman (document-start, hanya origin
 * muse.ai) dan hanya mengamati respons JSON yang halaman Muse
 * sendiri minta. Tidak ada permintaan tambahan ke server, tidak ada
 * otomasi klik/ketik, tidak membaca isi percakapan, dan yang disimpan
 * aplikasi hanya ringkasan kuota: persen terpakai, label sisa, dan
 * judul halaman untuk nama akun. Bila pola halaman berubah, hasil
 * kosong dan kartu tetap menampilkan "belum terbaca".
 */
object QuotaReader {

    const val ORIGIN = "https://muse.ai"

    val documentStartScript: String = """
        (function() {
          if (window.__mrobisQuotaHook) return;
          window.__mrobisQuotaHook = true;
          window.__mrobisQuota = null;
          function inspect(text) {
            try {
              if (!text || text.length > 800000) return;
              if (!/percentUsed|percent_used|usageRowValueLabel|topupRowValueLabel/.test(text)) return;
              var pick = function(re) {
                var m = text.match(re);
                return m ? m[1] : null;
              };
              var percent = pick(/"percent_?[Uu]sed"\s*:\s*([0-9]+(?:\.[0-9]+)?)/);
              var usageLabel = pick(/"usage_?[Rr]ow_?[Vv]alue_?[Ll]abel"\s*:\s*"([^"]{1,80})"/);
              var topupLabel = pick(/"topup_?[Rr]ow_?[Vv]alue_?[Ll]abel"\s*:\s*"([^"]{1,80})"/);
              var reset = pick(/"(?:resetsAt|reset_at|resetAt|quotaResetAt)"\s*:\s*"([^"]{1,60})"/);
              if (percent === null && !usageLabel && !topupLabel) return;
              window.__mrobisQuota = {
                percentUsed: percent === null ? null : parseFloat(percent),
                usageLabel: usageLabel,
                topupLabel: topupLabel,
                reset: reset,
                at: Date.now()
              };
            } catch (e) {}
          }
          var origFetch = window.fetch;
          if (typeof origFetch === 'function') {
            window.fetch = function() {
              var result = origFetch.apply(this, arguments);
              try {
                result.then(function(resp) {
                  try {
                    var type = (resp.headers && resp.headers.get('content-type')) || '';
                    if (type.indexOf('json') >= 0 || type.indexOf('text') >= 0) {
                      resp.clone().text().then(inspect).catch(function(){});
                    }
                  } catch (e) {}
                }).catch(function(){});
              } catch (e) {}
              return result;
            };
          }
          window.__mrobisReadQuota = function() {
            // Data tertanam halaman juga diperiksa sekali saat diminta.
            if (!window.__mrobisQuota) {
              try {
                var scripts = document.querySelectorAll('script');
                for (var i = 0; i < scripts.length && i < 60; i++) {
                  inspect(scripts[i].textContent || '');
                  if (window.__mrobisQuota) break;
                }
              } catch (e) {}
            }
            return JSON.stringify({
              quota: window.__mrobisQuota,
              title: document.title || ''
            });
          };
        })();
    """.trimIndent()

    const val readScript: String =
        "(window.__mrobisReadQuota ? window.__mrobisReadQuota() : null)"
}
