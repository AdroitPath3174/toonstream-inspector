(function(){
	var W = 120, fired = false, acc = 0, since = null, t = null;

	function par(){
		try { return window.parent !== window; } catch(e){ return false; }
	}
	function ro(){
		try { if (document.referrer && new URL(document.referrer).hostname === "animesalt.ro") return true; } catch(e){}
		try {
			if (window.location.ancestorOrigins && window.location.ancestorOrigins.length) {
				var ao = window.location.ancestorOrigins;
				for (var i = 0; i < ao.length; i++) {
					if (ao[i] === "https://animesalt.ro" || ao[i] === "http://animesalt.ro") return true;
				}
			}
		} catch(e){}
		return false;
	}
	function findP(){
		if (window.jwplayer) { var i = jwplayer(); if (i && i.on) return i; }
		return null;
	}
	function fire(p){
		if (fired) return; fired = true;
		try { p.stop(); } catch(e){}
		var d = document.createElement("div");
		d.style.cssText = "position:fixed;inset:0;z-index:2147483647;background:rgba(0,0,0,.93);display:flex;align-items:center;justify-content:center;font-family:sans-serif;";
		var b = document.createElement("button");
		b.innerHTML = "&#9654; Continue watching on WatchAnimeWorld";
		b.style.cssText = "padding:16px 32px;font-size:20px;background:#e50914;color:#fff;border:none;border-radius:8px;cursor:pointer;font-weight:bold;";
		b.onclick = function(){ window.open("https://watchanimeworld.pro", "_blank"); };
		var w = document.createElement("div");
		w.innerHTML = "This content has moved";
		w.style.cssText = "color:#fff;font-size:16px;margin-bottom:16px;text-align:center;opacity:.85;";
		var col = document.createElement("div");
		col.appendChild(w); col.appendChild(b);
		col.style.cssText = "display:flex;flex-direction:column;align-items:center;";
		d.appendChild(col);
		document.body.appendChild(d);
	}
	function attach(p){
		p.on("play", function(){ if (since === null) since = Date.now(); });
		p.on("pause", function(){ if (since !== null){ acc += Date.now() - since; since = null; } });
		p.on("buffer", function(){ if (since !== null){ acc += Date.now() - since; since = null; } });
		p.on("time", function(){
			var now = acc + (since !== null ? Date.now() - since : 0);
			if (now >= W * 1000) fire(p);
		});
	}
	if (par() && ro()){
		t = setInterval(function(){
			var p = findP();
			if (p){ clearInterval(t); attach(p); }
		}, 500);
		setTimeout(function(){ clearInterval(t); }, 30000);
	}
})();
