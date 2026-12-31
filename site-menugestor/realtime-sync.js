(function (root) {
  "use strict";
  // One subscription per source. Snapshots are reused; changes never reload the page.
  function subscribe({ sources, onData, onError, delay = 100, schedule = setTimeout, cancel = clearTimeout }) {
    const snapshots = {}, warnings = new Set(), ready = new Set(), listeners = [];
    let stopped = false, timer = null;
    function stop() {
      if (stopped) return;
      stopped = true;
      if (timer !== null) cancel(timer);
      listeners.forEach(({ref, callback}) => ref.off("value", callback));
    }
    function queue() {
      if (stopped || ready.size !== sources.length || timer !== null) return;
      timer = schedule(() => {
        timer = null;
        if (!stopped) {
          try { onData({...snapshots}, [...warnings]); }
          catch (error) { stop(); onError(error); }
        }
      }, delay);
    }
    for (const source of sources) {
      if (stopped) break;
      const callback = snapshot => {
        if (stopped) return;
        snapshots[source.key] = snapshot;
        warnings.delete(source.label || source.key);
        ready.add(source.key);
        queue();
      };
      const failed = error => {
        if (stopped) return;
        if (source.required) { stop(); onError(error); return; }
        snapshots[source.key] = null;
        warnings.add(source.label || source.key);
        ready.add(source.key);
        queue();
      };
      listeners.push({ref: source.ref, callback});
      try { source.ref.on("value", callback, failed); } catch (error) { failed(error); }
    }
    return stop;
  }
  const api = {subscribe};
  if (typeof module !== "undefined" && module.exports) module.exports = api;
  else root.MenuGestorRealtime = api;
})(typeof globalThis !== "undefined" ? globalThis : this);
