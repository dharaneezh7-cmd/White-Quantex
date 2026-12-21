import { Router } from 'express';
import multer from 'multer';
import { authMiddleware, isVerifiedAdmin, requireAuth } from '../middleware/auth.mjs';
import { uploadToDrive, streamFromDrive, deleteFromDrive } from '../services/gdriveService.mjs';

const router = Router();
router.use(authMiddleware);

const ALLOWED_MIME_PREFIXES = ['image/', 'video/', 'audio/'];
const ALLOWED_EXACT_MIMES = new Set([
  'application/pdf',
  'text/plain',
  'text/csv',
  'application/zip',
  'application/msword',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  'application/vnd.ms-excel',
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  'application/vnd.ms-powerpoint',
  'application/vnd.openxmlformats-officedocument.presentationml.presentation',
]);

const DRIVE_FILE_ID_REGEX = /^[a-zA-Z0-9_-]{10,120}$/;

const upload = multer({
  storage: multer.memoryStorage(),
  limits: {
    fileSize: 25 * 1024 * 1024, // 25 MB cap for in-memory uploads
  },
  fileFilter: (_req, file, cb) => {
    const mime = (file.mimetype || '').toLowerCase();
    const allowed =
      ALLOWED_MIME_PREFIXES.some((prefix) => mime.startsWith(prefix)) ||
      ALLOWED_EXACT_MIMES.has(mime);
    if (!allowed) {
      return cb(new Error('Unsupported file type. Only images, videos, audio, PDFs, and office documents are allowed.'));
    }
    cb(null, true);
  },
});

router.post('/upload', requireAuth, upload.single('file'), async (req, res) => {
  try {
    if (!req.file) {
      return res.status(400).json({ success: false, message: 'No file provided.' });
    }

    const result = await uploadToDrive(req.file.buffer, {
      fileName: req.file.originalname || `media_${Date.now()}`,
      mimeType: req.file.mimetype,
    });

    return res.status(201).json({
      success: true,
      message: 'File uploaded to Google Drive.',
      data: result,
    });
  } catch (err) {
    console.error('[GDrive Upload Error]', err.message);
    return res.status(500).json({
      success: false,
      message: 'Failed to upload file.',
    });
  }
});

router.get('/:fileId', async (req, res) => {
  if (!DRIVE_FILE_ID_REGEX.test(req.params.fileId || '')) {
    return res.status(400).json({ success: false, message: 'Invalid media identifier.' });
  }
  try {
    await streamFromDrive(req.params.fileId, req, res);
  } catch (err) {
    console.error('[GDrive Stream Error]', err.message);
    if (!res.headersSent) {
      res.status(404).json({ success: false, message: 'Media file not found.' });
    }
  }
});

router.delete('/:fileId', requireAuth, async (req, res) => {
  if (!DRIVE_FILE_ID_REGEX.test(req.params.fileId || '')) {
    return res.status(400).json({ success: false, message: 'Invalid media identifier.' });
  }
  if (!(await isVerifiedAdmin(req))) {
    return res.status(403).json({ success: false, message: 'Admin authorization required to delete media.' });
  }
  try {
    await deleteFromDrive(req.params.fileId);
    return res.json({ success: true, message: 'File deleted from Google Drive.' });
  } catch (err) {
    console.error('[GDrive Delete Error]', err.message);
    return res.status(500).json({
      success: false,
      message: 'Failed to delete file.',
    });
  }
});

export default router;
