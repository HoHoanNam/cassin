import { describe, expect, it } from 'vitest';

import { avatarSrc } from './avatar';

describe('avatarSrc', () => {
  it('inserts a square, face-centred, retina-sized transformation for Cloudinary links', () => {
    expect(avatarSrc('https://res.cloudinary.com/demo/image/upload/v17/cassin/avatars/user-1.png', 36)).toBe(
      'https://res.cloudinary.com/demo/image/upload/c_fill,g_face,w_72,h_72,f_auto,q_auto/v17/cassin/avatars/user-1.png',
    );
  });

  it('keeps other links as they are', () => {
    expect(avatarSrc('data:image/png;base64,AAAA', 36)).toBe('data:image/png;base64,AAAA');
  });

  it('returns null when there is no avatar', () => {
    expect(avatarSrc(null, 36)).toBeNull();
    expect(avatarSrc(undefined, 36)).toBeNull();
    expect(avatarSrc('', 36)).toBeNull();
  });
});
