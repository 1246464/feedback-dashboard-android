// A Function can scale to zero between preview and confirmation.
function firebasePreviewStore(db) {
  const reference = ({ company, uid }) =>
    db.ref("previasCensoPainel").child(company).child(Buffer.from(uid).toString("base64url"));

  return {
    async save(ctx, preview) {
      const result = await reference(ctx).transaction((current) =>
        current?.lockedUntil > Date.now() ? undefined : preview, undefined, false);
      return result.committed;
    },
    async claim(ctx, token) {
      const result = await reference(ctx).transaction((current) => {
        const now = Date.now();
        // A transaction may start with an empty local cache and retry with the server value.
        if (current === null) return null;
        if (current.token !== token || current.expires <= now || current.lockedUntil > now) return;
        return { ...current, lockedUntil: now + 75_000 };
      }, undefined, false);
      return result.committed ? result.snapshot.val() : null;
    },
    async finish(ctx, preview, completed) {
      await reference(ctx).transaction((current) => {
        if (current === null) return null;
        if (current.token !== preview.token || current.lockedUntil !== preview.lockedUntil) return;
        if (completed) return null;
        return { ...current, lockedUntil: 0 };
      }, undefined, false);
    }
  };
}

module.exports = { firebasePreviewStore };
