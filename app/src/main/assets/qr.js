// Generador de códigos QR mínimo (modo byte, corrección M, versiones 1-9).
// Sin dependencias y en ES5 para WebViews antiguos. Uso:
//   var m = QR.matriz("https://ntfy.sh/tema");   // array de filas de booleanos
//   QR.pintar(canvas, "texto", 6);                // dibuja en un <canvas>
var QR = (function () {
  var EXP = [], LOG = [], i, x = 1;
  for (i = 0; i < 255; i++) { EXP[i] = x; LOG[x] = i; x <<= 1; if (x & 0x100) x ^= 0x11D; }
  for (i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
  function mul(a, b) { return (a === 0 || b === 0) ? 0 : EXP[LOG[a] + LOG[b]]; }

  // Por versión (1..9), nivel M
  var ECC = [0, 10, 16, 26, 18, 24, 16, 18, 22, 22];
  var BLK = [0, 1, 1, 1, 2, 2, 4, 4, 4, 5];

  function rawModulos(v) {
    var r = (16 * v + 128) * v + 64, n;
    if (v >= 2) { n = Math.floor(v / 7) + 2; r -= (25 * n - 10) * n - 55; if (v >= 7) r -= 36; }
    return r;
  }
  function capacidad(v) { return Math.floor(rawModulos(v) / 8) - ECC[v] * BLK[v]; }
  function bit(n, i) { return ((n >>> i) & 1) !== 0; }

  function divisor(grado) {
    var r = [], raiz = 1, i, j;
    for (i = 0; i < grado - 1; i++) r.push(0);
    r.push(1);
    for (i = 0; i < grado; i++) {
      for (j = 0; j < grado; j++) { r[j] = mul(r[j], raiz); if (j + 1 < grado) r[j] ^= r[j + 1]; }
      raiz = mul(raiz, 2);
    }
    return r;
  }
  function resto(datos, div) {
    var r = [], i, j, f;
    for (i = 0; i < div.length; i++) r.push(0);
    for (i = 0; i < datos.length; i++) {
      f = datos[i] ^ r.shift(); r.push(0);
      for (j = 0; j < div.length; j++) r[j] ^= mul(div[j], f);
    }
    return r;
  }

  function utf8(s) {
    var t = unescape(encodeURIComponent(s)), r = [], i;
    for (i = 0; i < t.length; i++) r.push(t.charCodeAt(i));
    return r;
  }

  function matriz(texto) {
    var bytes = utf8(texto), v, i, j;
    for (v = 1; v <= 9; v++) if (capacidad(v) >= bytes.length + 2) break;
    if (v > 9) throw new Error("Texto demasiado largo para el QR");
    var cap = capacidad(v), bits = [];
    function poner(val, n) { for (var k = n - 1; k >= 0; k--) bits.push((val >>> k) & 1); }
    poner(4, 4); poner(bytes.length, 8);
    for (i = 0; i < bytes.length; i++) poner(bytes[i], 8);
    poner(0, Math.min(4, cap * 8 - bits.length));
    while (bits.length % 8) bits.push(0);
    var datos = [];
    for (i = 0; i < bits.length; i += 8) { var b = 0; for (j = 0; j < 8; j++) b = (b << 1) | bits[i + j]; datos.push(b); }
    for (i = 0; datos.length < cap; i++) datos.push(i % 2 ? 0x11 : 0xEC);

    // Bloques + corrección de errores, intercalados
    var nb = BLK[v], le = ECC[v], total = Math.floor(rawModulos(v) / 8);
    var cortos = nb - total % nb, largoCorto = Math.floor(total / nb), div = divisor(le), bloques = [], k = 0;
    for (i = 0; i < nb; i++) {
      var d = datos.slice(k, k + largoCorto - le + (i < cortos ? 0 : 1));
      k += d.length;
      var e = resto(d, div);
      if (i < cortos) d.push(0);
      bloques.push(d.concat(e));
    }
    var cw = [];
    for (i = 0; i < bloques[0].length; i++)
      for (j = 0; j < bloques.length; j++)
        if (i !== largoCorto - le || j >= cortos) cw.push(bloques[j][i]);

    // Matriz
    var n = v * 4 + 17, M = [], F = [];
    for (i = 0; i < n; i++) { M.push([]); F.push([]); for (j = 0; j < n; j++) { M[i].push(false); F[i].push(false); } }
    function fn(x, y, oscuro) { M[y][x] = oscuro; F[y][x] = true; }

    for (i = 0; i < n; i++) { fn(6, i, i % 2 === 0); fn(i, 6, i % 2 === 0); }
    function buscador(cx, cy) {
      for (var dy = -4; dy <= 4; dy++) for (var dx = -4; dx <= 4; dx++) {
        var dist = Math.max(Math.abs(dx), Math.abs(dy)), xx = cx + dx, yy = cy + dy;
        if (xx >= 0 && xx < n && yy >= 0 && yy < n) fn(xx, yy, dist !== 2 && dist !== 4);
      }
    }
    buscador(3, 3); buscador(n - 4, 3); buscador(3, n - 4);
    var al = [];
    if (v > 1) {
      var na = Math.floor(v / 7) + 2, paso = Math.ceil((v * 4 + 4) / (na * 2 - 2)) * 2, pos;
      al = [6];
      for (pos = n - 7; al.length < na; pos -= paso) al.splice(1, 0, pos);
    }
    for (i = 0; i < al.length; i++) for (j = 0; j < al.length; j++) {
      if ((i === 0 && j === 0) || (i === 0 && j === al.length - 1) || (i === al.length - 1 && j === 0)) continue;
      for (var ay = -2; ay <= 2; ay++) for (var ax = -2; ax <= 2; ax++)
        fn(al[i] + ax, al[j] + ay, Math.max(Math.abs(ax), Math.abs(ay)) !== 1);
    }
    function formato(mask) {
      var d = (0 << 3) | mask, r = d, q;               // nivel M = 00
      for (q = 0; q < 10; q++) r = (r << 1) ^ ((r >>> 9) * 0x537);
      var b = ((d << 10) | r) ^ 0x5412;
      for (q = 0; q <= 5; q++) fn(8, q, bit(b, q));
      fn(8, 7, bit(b, 6)); fn(8, 8, bit(b, 7)); fn(7, 8, bit(b, 8));
      for (q = 9; q < 15; q++) fn(14 - q, 8, bit(b, q));
      for (q = 0; q < 8; q++) fn(n - 1 - q, 8, bit(b, q));
      for (q = 8; q < 15; q++) fn(8, n - 15 + q, bit(b, q));
      fn(8, n - 8, true);
    }
    formato(0);
    if (v >= 7) {
      var r = v, q;
      for (q = 0; q < 12; q++) r = (r << 1) ^ ((r >>> 11) * 0x1F25);
      var vb = (v << 12) | r;
      for (q = 0; q < 18; q++) { var bb = bit(vb, q), a = n - 11 + q % 3, c = Math.floor(q / 3); fn(a, c, bb); fn(c, a, bb); }
    }

    // Datos en zigzag
    var idx = 0, der, vert, x2, y2, sube;
    for (der = n - 1; der >= 1; der -= 2) {
      if (der === 6) der = 5;
      for (vert = 0; vert < n; vert++) for (j = 0; j < 2; j++) {
        x2 = der - j; sube = ((der + 1) & 2) === 0; y2 = sube ? n - 1 - vert : vert;
        if (!F[y2][x2] && idx < cw.length * 8) { M[y2][x2] = bit(cw[idx >>> 3], 7 - (idx & 7)); idx++; }
      }
    }

    function mascara(m) {
      for (var y = 0; y < n; y++) for (var x = 0; x < n; x++) {
        if (F[y][x]) continue;
        var inv;
        switch (m) {
          case 0: inv = (x + y) % 2 === 0; break;
          case 1: inv = y % 2 === 0; break;
          case 2: inv = x % 3 === 0; break;
          case 3: inv = (x + y) % 3 === 0; break;
          case 4: inv = (Math.floor(x / 3) + Math.floor(y / 2)) % 2 === 0; break;
          case 5: inv = x * y % 2 + x * y % 3 === 0; break;
          case 6: inv = (x * y % 2 + x * y % 3) % 2 === 0; break;
          default: inv = ((x + y) % 2 + x * y % 3) % 2 === 0;
        }
        if (inv) M[y][x] = !M[y][x];
      }
    }
    function penal() {
      var p = 0, y, x, run, oscuros = 0;
      for (y = 0; y < n; y++) {
        run = 1;
        for (x = 1; x <= n; x++) {
          if (x < n && M[y][x] === M[y][x - 1]) run++;
          else { if (run >= 5) p += run - 2; run = 1; }
        }
      }
      for (x = 0; x < n; x++) {
        run = 1;
        for (y = 1; y <= n; y++) {
          if (y < n && M[y][x] === M[y - 1][x]) run++;
          else { if (run >= 5) p += run - 2; run = 1; }
        }
      }
      for (y = 0; y < n - 1; y++) for (x = 0; x < n - 1; x++)
        if (M[y][x] === M[y][x + 1] && M[y][x] === M[y + 1][x] && M[y][x] === M[y + 1][x + 1]) p += 3;
      for (y = 0; y < n; y++) for (x = 0; x < n; x++) if (M[y][x]) oscuros++;
      p += Math.floor(Math.abs(oscuros * 20 - n * n * 10) / (n * n)) * 10;
      return p;
    }
    var mejor = 0, minP = Infinity, m;
    for (m = 0; m < 8; m++) {
      mascara(m); formato(m);
      var pp = penal();
      if (pp < minP) { minP = pp; mejor = m; }
      mascara(m);
    }
    mascara(mejor); formato(mejor);
    return M;
  }

  function pintar(canvas, texto, escala) {
    var M = matriz(texto), n = M.length, borde = 4, t = (n + borde * 2) * escala, ctx, y, x;
    canvas.width = t; canvas.height = t;
    ctx = canvas.getContext("2d");
    ctx.fillStyle = "#ffffff"; ctx.fillRect(0, 0, t, t);
    ctx.fillStyle = "#2b1d12";
    for (y = 0; y < n; y++) for (x = 0; x < n; x++)
      if (M[y][x]) ctx.fillRect((x + borde) * escala, (y + borde) * escala, escala, escala);
  }

  return { matriz: matriz, pintar: pintar };
})();
if (typeof module !== "undefined") module.exports = QR;
