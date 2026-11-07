import { test } from 'node:test';
import assert from 'node:assert/strict';

const BASE_URL = process.env.API_BASE_URL || 'https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app';

test('Cross-Platform API Contract Suite', async (t) => {
  await t.test('1. Backend System Ping Contract (GET /api/v1/system/ping)', async () => {
    const res = await fetch(`${BASE_URL}/api/v1/system/ping`);
    assert.equal(res.status, 200, 'Ping endpoint should return 200');
    const body = await res.json();
    assert.equal(body.success, true);
    assert.equal(body.data.status, 'OK');
    assert.ok(body.data.serverTime, 'serverTime ISO string must exist');
  });

  await t.test('2. Public Spaces Contract (GET /api/v1/spaces)', async () => {
    const res = await fetch(`${BASE_URL}/api/v1/spaces`);
    assert.equal(res.status, 200, 'Public spaces endpoint should return 200');
    const body = await res.json();
    assert.equal(body.success, true);
    assert.ok(Array.isArray(body.data.content), 'Spaces content should be an array');
    
    // Invariant: Unapproved/Hidden spaces must not leak into public space list
    for (const space of body.data.content) {
      assert.notEqual(space.status, 'PENDING_REVIEW', `Space ${space.id} should not be PENDING_REVIEW`);
      assert.notEqual(space.status, 'HIDDEN', `Space ${space.id} should not be HIDDEN`);
    }
  });

  await t.test('3. Community Feed Contract (GET /api/v1/community/posts)', async () => {
    const res = await fetch(`${BASE_URL}/api/v1/community/posts`);
    assert.equal(res.status, 200, 'Community posts endpoint should return 200');
    const body = await res.json();
    assert.equal(body.success, true);
    assert.ok(Array.isArray(body.data.content), 'Posts content should be an array');
    if (body.data.content.length > 0) {
      const first = body.data.content[0];
      assert.ok(typeof first.id === 'number', 'Post id should be number');
      assert.ok(typeof first.title === 'string', 'Post title should be string');
      assert.ok(typeof first.author?.name === 'string', 'Author name should be string');
      assert.ok(typeof first.author?.role === 'string', 'Author role should be string');
    }
  });

  await t.test('4. Security Boundary: Admin API rejects unauthenticated requests', async () => {
    const res = await fetch(`${BASE_URL}/api/v1/admin/spaces`);
    assert.ok(res.status === 401 || res.status === 403, `Expected 401 or 403, got ${res.status}`);
  });

  await t.test('5. Security Boundary: Admin API rejects invalid token', async () => {
    const res = await fetch(`${BASE_URL}/api/v1/admin/spaces`, {
      headers: { 'Authorization': 'Bearer invalid_jwt_token' }
    });
    assert.ok(res.status === 401 || res.status === 403, `Expected 401 or 403, got ${res.status}`);
  });
});
