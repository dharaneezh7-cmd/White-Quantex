import { Readable } from 'stream';

async function getAccessToken() {
  const clientId = process.env.GDRIVE_CLIENT_ID;
  const clientSecret = process.env.GDRIVE_CLIENT_SECRET;
  const refreshToken = process.env.GDRIVE_REFRESH_TOKEN;

  if (!clientId || !clientSecret || !refreshToken) {
    throw new Error('Google Drive OAuth credentials (GDRIVE_CLIENT_ID, GDRIVE_CLIENT_SECRET, GDRIVE_REFRESH_TOKEN) are not configured.');
  }

  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      client_id: clientId,
      client_secret: clientSecret,
      refresh_token: refreshToken,
      grant_type: 'refresh_token',
    }),
  });

  const data = await res.json();
  if (!res.ok || !data.access_token) {
    throw new Error(data.error_description || data.error || 'Failed to refresh Google Drive access token.');
  }
  return data.access_token;
}

export async function uploadToDrive(bufferOrStream, { fileName, mimeType }) {
  const accessToken = await getAccessToken();
  const folderId = process.env.GDRIVE_FOLDER_ID;
  const contentType = mimeType || 'application/octet-stream';

  // 1. Initiate resumable upload session
  const initRes = await fetch(
    'https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,mimeType,size,webViewLink,webContentLink',
    {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${accessToken}`,
        'Content-Type': 'application/json; charset=UTF-8',
        'X-Upload-Content-Type': contentType,
      },
      body: JSON.stringify({
        name: fileName,
        ...(folderId ? { parents: [folderId] } : {}),
      }),
    }
  );

  if (!initRes.ok) {
    const errText = await initRes.text();
    throw new Error(`Google Drive upload init failed: ${errText}`);
  }

  const uploadUrl = initRes.headers.get('location');
  if (!uploadUrl) {
    throw new Error('Google Drive did not return a resumable upload location.');
  }

  // 2. Upload the file stream or buffer
  const uploadRes = await fetch(uploadUrl, {
    method: 'PUT',
    headers: {
      'Content-Type': contentType,
    },
    body: bufferOrStream,
    ...(Buffer.isBuffer(bufferOrStream) ? {} : { duplex: 'half' }),
  });

  if (!uploadRes.ok) {
    const errText = await uploadRes.text();
    throw new Error(`Google Drive upload failed: ${errText}`);
  }

  const file = await uploadRes.json();

  // 3. Make file readable via link (best effort; Workspace domains may restrict public sharing)
  try {
    await fetch(`https://www.googleapis.com/drive/v3/files/${encodeURIComponent(file.id)}/permissions`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${accessToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ role: 'reader', type: 'anyone' }),
    });
  } catch {
    // Backend proxy /api/node/media/:fileId still works
  }

  return {
    fileId: file.id,
    name: file.name,
    mimeType: file.mimeType,
    size: file.size ? Number(file.size) : undefined,
    webViewLink: file.webViewLink,
    webContentLink: file.webContentLink,
    directUrl: `https://drive.google.com/uc?export=view&id=${file.id}`,
    proxyUrl: `/api/node/media/${file.id}`,
  };
}

export async function streamFromDrive(fileId, req, res) {
  const accessToken = await getAccessToken();

  const metaRes = await fetch(
    `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}?fields=name,mimeType,size`,
    {
      headers: { Authorization: `Bearer ${accessToken}` },
    }
  );
  if (!metaRes.ok) {
    throw new Error('Media file not found in Google Drive.');
  }
  const meta = await metaRes.json();

  const headers = { Authorization: `Bearer ${accessToken}` };
  if (req?.headers?.range) {
    headers.Range = req.headers.range;
  }

  const fileRes = await fetch(
    `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}?alt=media`,
    { headers }
  );
  if (!fileRes.ok || !fileRes.body) {
    throw new Error('Failed to stream media from Google Drive.');
  }

  res.status(fileRes.status);
  res.setHeader('Content-Type', meta.mimeType || 'application/octet-stream');
  res.setHeader('Accept-Ranges', 'bytes');
  const contentRange = fileRes.headers.get('content-range');
  if (contentRange) res.setHeader('Content-Range', contentRange);
  const contentLength = fileRes.headers.get('content-length');
  if (contentLength) res.setHeader('Content-Length', contentLength);
  if (meta.name) {
    res.setHeader('Content-Disposition', `inline; filename="${encodeURIComponent(meta.name)}"`);
  }

  Readable.fromWeb(fileRes.body).pipe(res);
}

export async function deleteFromDrive(fileId) {
  const accessToken = await getAccessToken();
  const res = await fetch(
    `https://www.googleapis.com/drive/v3/files/${encodeURIComponent(fileId)}`,
    {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${accessToken}` },
    }
  );
  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Failed to delete file from Google Drive: ${errText}`);
  }
}
