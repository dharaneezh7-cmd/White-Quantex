import { Router } from "express"
import { Community } from "../models/Community.mjs"
import { CommunityMessage } from "../models/CommunityMessage.mjs"
import { Member } from "../models/Member.mjs"
import { authMiddleware, requireAuth, isVerifiedAdmin } from "../middleware/auth.mjs"
import { sanitizeHtml } from "../utils/security.mjs"

const router = Router()

// Apply authentication middleware to all routes (populates req.user if present)
router.use(authMiddleware)

function canAccessCommunity(c, userId, adminOk) {
  return Boolean(
    !c.isPrivate ||
    adminOk ||
    (userId &&
      (c.createdByWqUserId === userId ||
        (c.members || []).includes(userId) ||
        (c.moderatorWqUserIds || []).includes(userId)))
  )
}

function isCommunityModeratorOrOwner(c, userId, adminOk) {
  return Boolean(
    adminOk ||
    (userId &&
      (c.createdByWqUserId === userId ||
        (c.moderatorWqUserIds || []).includes(userId)))
  )
}

function formatCommunity(c, userId, adminOk = false) {
  const isOwner = Boolean(userId && c.createdByWqUserId === userId)
  const isModerator = Boolean(userId && (c.moderatorWqUserIds || []).includes(userId))
  const isJoined = Boolean(userId && (c.members || []).includes(userId))
  const hasAccess = canAccessCommunity(c, userId, adminOk)
  const canModerate = isCommunityModeratorOrOwner(c, userId, adminOk)

  return {
    id: c._id.toString(),
    name: c.name,
    slug: c.slug,
    description: c.description,
    coverImageUrl: c.coverImageUrl || "",
    iconUrl: c.iconUrl || "",
    memberCount: c.memberCount || 1,
    membersCount: c.memberCount || 1,
    postCount: c.postCount || 0,
    isPrivate: Boolean(c.isPrivate),
    hasAccess,
    isModerator,
    moderatorWqUserIds: hasAccess ? (c.moderatorWqUserIds || []) : [],
    hasPendingJoinRequest: Boolean(userId && (c.joinRequests || []).some((r) => r.wqUserId === userId)),
    pendingJoinRequestsCount: canModerate ? (c.joinRequests || []).length : 0,
    rules: hasAccess ? (c.rules || []) : [],
    categories: c.categories || [],
    members: hasAccess ? (c.members || []) : [],
    createdBy: c.createdByWqUserId,
    ownerId: c.createdByWqUserId,
    ownerName: c.ownerName || (isOwner ? "You" : "Community Lead"),
    ownerUsername: c.ownerUsername || "",
    isOwner,
    isJoined,
    createdAt: c.createdAt,
    updatedAt: c.updatedAt,
  }
}

// GET /api/communities - List all hubs (private hubs are listed but access-restricted)
router.get("/", async (req, res) => {
  try {
    const communities = await Community.find().sort({ memberCount: -1 }).lean()
    const userId = req.user?.id
    const adminOk = await isVerifiedAdmin(req)

    const formatted = communities.map((c) => formatCommunity(c, userId, adminOk))

    res.json({
      success: true,
      message: "Communities retrieved",
      data: formatted,
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// GET /api/communities/:id - Single hub details
router.get("/:id", async (req, res) => {
  try {
    const isObjectId = /^[0-9a-fA-F]{24}$/.test(req.params.id)
    const query = isObjectId ? { _id: req.params.id } : { slug: req.params.id }
    const c = await Community.findOne(query).lean()

    if (!c) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const userId = req.user?.id
    const adminOk = await isVerifiedAdmin(req)
    if (!canAccessCommunity(c, userId, adminOk)) {
      return res.status(403).json({ success: false, message: "This community is private." })
    }

    const formatted = formatCommunity(c, userId, adminOk)
    const memberDocs = await Member.find({ wqUserId: { $in: c.members || [] } })
      .select("wqUserId name username avatarUrl")
      .lean()
    formatted.memberDetails = memberDocs.map((m) => ({
      wqUserId: m.wqUserId,
      name: m.name || m.username || m.wqUserId,
      username: m.username || "",
      avatarUrl: m.avatarUrl || "",
    }))

    res.json({
      success: true,
      message: "Community details retrieved",
      data: formatted,
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// POST /api/communities - Create Hub (Strict Ownership Binding)
router.post("/", requireAuth, async (req, res) => {
  try {
    const { name, description, category, isPrivate, rules, coverImageUrl, iconUrl } = req.body
    
    // Ownership MUST strictly bind to authenticated user
    const user = req.user
    const createdByWqUserId = user.id

    if (!name || !name.trim()) {
      return res.status(400).json({ success: false, message: "Community name is required." })
    }

    const slug = name
      .toLowerCase()
      .trim()
      .replace(/[^a-z0-9]+/g, "-")
      .replace(/^-+|-+$/g, "")

    const existing = await Community.findOne({ $or: [{ name: name.trim() }, { slug }] })
    if (existing) {
      return res.status(409).json({ success: false, message: "A community hub with this name already exists." })
    }

    const comm = new Community({
      name: sanitizeHtml(name.trim()),
      slug,
      description: sanitizeHtml(description?.trim() || "An official White Quantex community hub."),
      coverImageUrl: coverImageUrl || "",
      iconUrl: iconUrl || "",
      memberCount: 1,
      members: [createdByWqUserId], // Creator automatically becomes first member
      isPrivate: Boolean(isPrivate),
      createdByWqUserId, // Strict ownership assigned to authenticated user
      ownerName: user.name,
      ownerUsername: user.username,
      categories: category ? [category] : ["General"],
      rules: rules && rules.length > 0 ? rules : ["Professional conduct required", "Verified secondary transactions only"],
    })

    await comm.save()

    res.status(201).json({
      success: true,
      message: "Community hub created successfully",
      data: formatCommunity(comm, createdByWqUserId),
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// PUT /api/communities/:id - Edit Hub (Owner Only)
router.put("/:id", requireAuth, async (req, res) => {
  try {
    const comm = await Community.findById(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community hub not found." })
    }

    // Enforce ownership authorization
    if (comm.createdByWqUserId !== req.user.id) {
      return res.status(403).json({
        success: false,
        message: "Forbidden. Only the hub owner can edit this community hub.",
      })
    }

    const { description, category, isPrivate, rules, coverImageUrl, iconUrl } = req.body

    if (description !== undefined) comm.description = description.trim()
    if (category) comm.categories = [category]
    if (isPrivate !== undefined) comm.isPrivate = Boolean(isPrivate)
    if (rules && Array.isArray(rules)) comm.rules = rules
    if (coverImageUrl !== undefined) comm.coverImageUrl = coverImageUrl
    if (iconUrl !== undefined) comm.iconUrl = iconUrl

    // Owner ID and creator remain immutable
    await comm.save()

    res.json({
      success: true,
      message: "Community hub updated successfully",
      data: formatCommunity(comm, req.user.id),
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// DELETE /api/communities/:id - Delete Hub (Owner or Verified Admin)
router.delete("/:id", async (req, res) => {
  try {
    const adminAuthorized = await isVerifiedAdmin(req)
    if (!req.user?.id && !adminAuthorized) {
      return res.status(401).json({
        success: false,
        message: "Authentication required. Please sign in to perform this action.",
      })
    }

    const comm = await Community.findById(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community hub not found." })
    }

    // Enforce ownership or verified admin authorization
    if (comm.createdByWqUserId !== req.user?.id && !adminAuthorized) {
      return res.status(403).json({
        success: false,
        message: "Forbidden. Only the hub owner or an admin can delete this community hub.",
      })
    }

    await Community.findByIdAndDelete(req.params.id)

    res.json({
      success: true,
      message: "Community hub deleted successfully",
      data: { id: req.params.id },
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// POST /api/communities/:id/join - Join Hub
router.post("/:id/join", requireAuth, async (req, res) => {
  try {
    const wqUserId = req.user.id
    const comm = await Community.findById(req.params.id)

    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    if (comm.isPrivate && !canAccessCommunity(comm, wqUserId, await isVerifiedAdmin(req))) {
      return res.status(403).json({ success: false, message: "This community is private." })
    }

    if (!comm.members.includes(wqUserId)) {
      comm.members.push(wqUserId)
      comm.memberCount = comm.members.length
      await comm.save()
    }

    res.json({
      success: true,
      message: "Joined community hub",
      data: { id: comm._id.toString(), isJoined: true, memberCount: comm.memberCount },
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// DELETE /api/communities/:id/join - Leave Hub
router.delete("/:id/join", requireAuth, async (req, res) => {
  try {
    const wqUserId = req.user.id
    const comm = await Community.findById(req.params.id)

    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    if (comm.isPrivate && !canAccessCommunity(comm, wqUserId, await isVerifiedAdmin(req))) {
      return res.status(403).json({ success: false, message: "This community is private." })
    }

    if (comm.members.includes(wqUserId)) {
      comm.members = comm.members.filter((m) => m !== wqUserId)
      comm.memberCount = comm.members.length
      await comm.save()
    }

    res.json({
      success: true,
      message: "Left community hub",
      data: { id: comm._id.toString(), isJoined: false, memberCount: comm.memberCount },
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// GET /api/communities/:id/messages - Get messages in community WhatsApp-style group chat
router.get("/:id/messages", async (req, res) => {
  try {
    const isObjectId = /^[0-9a-fA-F]{24}$/.test(req.params.id)
    const comm = await Community.findOne(isObjectId ? { _id: req.params.id } : { slug: req.params.id }).lean()
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const adminOk = await isVerifiedAdmin(req)
    if (!canAccessCommunity(comm, req.user?.id, adminOk)) {
      return res.status(403).json({ success: false, message: "This community is private." })
    }

    const commId = comm._id.toString()
    const messages = await CommunityMessage.find({ communityId: commId, isDeleted: false })
      .sort({ createdAt: 1 })
      .limit(100)
      .lean()

    const formatted = messages.map((m) => ({
      id: m._id.toString(),
      communityId: m.communityId,
      senderWqUserId: m.senderWqUserId,
      senderName: m.senderName,
      senderUsername: m.senderUsername,
      senderAvatarUrl: m.senderAvatarUrl,
      content: m.content,
      mediaUrl: m.mediaUrl,
      reactions: m.reactions || [],
      createdAt: m.createdAt,
    }))

    res.json({
      success: true,
      message: "Community messages retrieved",
      data: formatted,
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// POST /api/communities/:id/messages - Send message to community WhatsApp-style group chat
router.post("/:id/messages", requireAuth, async (req, res) => {
  try {
    const isObjectId = /^[0-9a-fA-F]{24}$/.test(req.params.id)
    const comm = await Community.findOne(isObjectId ? { _id: req.params.id } : { slug: req.params.id })
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const adminOk = await isVerifiedAdmin(req)
    if (!canAccessCommunity(comm, req.user?.id, adminOk)) {
      return res.status(403).json({ success: false, message: "This community is private." })
    }

    const { content, mediaUrl } = req.body
    if ((!content || !content.trim()) && (!mediaUrl || !mediaUrl.trim())) {
      return res.status(400).json({ success: false, message: "Message content or attachment is required" })
    }

    const user = req.user
    const senderWqUserId = user.id

    // Check if user has joined this community (or is the owner)
    const isMember = (comm.members || []).includes(senderWqUserId) || comm.createdByWqUserId === senderWqUserId
    if (!isMember) {
      return res.status(403).json({
        success: false,
        message: "You must join this community before you can send messages in the group chat.",
      })
    }

    const senderName = user.name || "Ecosystem Participant"
    const senderUsername = user.username || ""

    // Fetch avatar if available
    const member = await Member.findOne({ wqUserId: senderWqUserId }).lean()
    const senderAvatarUrl = member?.avatarUrl || member?.avatar || ""

    const msg = new CommunityMessage({
      communityId: comm._id.toString(),
      senderWqUserId,
      senderName,
      senderUsername,
      senderAvatarUrl,
      content: content ? sanitizeHtml(content.trim()) : "",
      mediaUrl: mediaUrl ? mediaUrl.trim() : "",
    })

    await msg.save()

    res.status(201).json({
      success: true,
      message: "Message sent",
      data: {
        id: msg._id.toString(),
        communityId: msg.communityId,
        senderWqUserId: msg.senderWqUserId,
        senderName: msg.senderName,
        senderUsername: msg.senderUsername,
        senderAvatarUrl: msg.senderAvatarUrl,
        content: msg.content,
        mediaUrl: msg.mediaUrl,
        reactions: msg.reactions,
        createdAt: msg.createdAt,
      },
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// POST /api/communities/:id/messages/:msgId/reaction - React to message
router.post("/:id/messages/:msgId/reaction", requireAuth, async (req, res) => {
  try {
    const { emoji } = req.body
    if (!emoji) {
      return res.status(400).json({ success: false, message: "Emoji required" })
    }

    const msg = await CommunityMessage.findById(req.params.msgId)
    if (!msg) {
      return res.status(404).json({ success: false, message: "Message not found" })
    }

    const userId = req.user.id
    const existingIndex = msg.reactions.findIndex((r) => r.wqUserId === userId && r.emoji === emoji)
    if (existingIndex > -1) {
      msg.reactions.splice(existingIndex, 1)
    } else {
      msg.reactions.push({
        emoji,
        wqUserId: userId,
        username: req.user.username || "",
      })
    }

    await msg.save()

    res.json({
      success: true,
      message: "Reaction updated",
      data: msg.reactions,
      timestamp: new Date().toISOString(),
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// ── Private Community Join Requests & Moderators (Max 4) ─────────────────────

async function findCommunityByParam(idOrSlug) {
  const isObjectId = /^[0-9a-fA-F]{24}$/.test(idOrSlug)
  return Community.findOne(isObjectId ? { _id: idOrSlug } : { slug: idOrSlug })
}

// POST /api/communities/:id/join-request - Request to join a private community
router.post("/:id/join-request", requireAuth, async (req, res) => {
  try {
    const comm = await findCommunityByParam(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const userId = req.user.id
    if (comm.createdByWqUserId === userId || (comm.members || []).includes(userId)) {
      return res.status(400).json({ success: false, message: "You are already a member of this community." })
    }

    const alreadyPending = (comm.joinRequests || []).some((r) => r.wqUserId === userId)
    if (alreadyPending) {
      return res.json({
        success: true,
        message: "Join request already pending.",
        data: { id: comm._id.toString(), hasPendingJoinRequest: true },
      })
    }

    comm.joinRequests = comm.joinRequests || []
    comm.joinRequests.push({
      wqUserId: userId,
      name: req.user.name || "",
      username: req.user.username || "",
      avatarUrl: req.user.avatarUrl || "",
      requestedAt: new Date(),
    })
    await comm.save()

    res.status(201).json({
      success: true,
      message: "Join request submitted. Awaiting moderator or owner approval.",
      data: { id: comm._id.toString(), hasPendingJoinRequest: true },
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// DELETE /api/communities/:id/join-request - Cancel own pending join request
router.delete("/:id/join-request", requireAuth, async (req, res) => {
  try {
    const comm = await findCommunityByParam(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const userId = req.user.id
    comm.joinRequests = (comm.joinRequests || []).filter((r) => r.wqUserId !== userId)
    await comm.save()

    res.json({
      success: true,
      message: "Join request cancelled.",
      data: { id: comm._id.toString(), hasPendingJoinRequest: false },
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// GET /api/communities/:id/join-requests - List pending join requests (Moderator, Owner, or Admin only)
router.get("/:id/join-requests", requireAuth, async (req, res) => {
  try {
    const comm = await findCommunityByParam(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const adminOk = await isVerifiedAdmin(req)
    if (!isCommunityModeratorOrOwner(comm, req.user.id, adminOk)) {
      return res.status(403).json({ success: false, message: "Only community moderators or the owner can view join requests." })
    }

    res.json({
      success: true,
      data: comm.joinRequests || [],
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// POST /api/communities/:id/join-requests/:targetUserId/approve - Accept join request (Moderator, Owner, or Admin only)
router.post("/:id/join-requests/:targetUserId/approve", requireAuth, async (req, res) => {
  try {
    const comm = await findCommunityByParam(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const adminOk = await isVerifiedAdmin(req)
    if (!isCommunityModeratorOrOwner(comm, req.user.id, adminOk)) {
      return res.status(403).json({ success: false, message: "Only community moderators or the owner can accept join requests." })
    }

    const { targetUserId } = req.params
    comm.joinRequests = (comm.joinRequests || []).filter((r) => r.wqUserId !== targetUserId)
    if (!comm.members.includes(targetUserId)) {
      comm.members.push(targetUserId)
      comm.memberCount = comm.members.length
    }
    await comm.save()

    res.json({
      success: true,
      message: "Join request approved.",
      data: { id: comm._id.toString(), memberCount: comm.memberCount, pendingJoinRequestsCount: comm.joinRequests.length },
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// POST /api/communities/:id/join-requests/:targetUserId/reject - Reject join request (Moderator, Owner, or Admin only)
router.post("/:id/join-requests/:targetUserId/reject", requireAuth, async (req, res) => {
  try {
    const comm = await findCommunityByParam(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const adminOk = await isVerifiedAdmin(req)
    if (!isCommunityModeratorOrOwner(comm, req.user.id, adminOk)) {
      return res.status(403).json({ success: false, message: "Only community moderators or the owner can reject join requests." })
    }

    const { targetUserId } = req.params
    comm.joinRequests = (comm.joinRequests || []).filter((r) => r.wqUserId !== targetUserId)
    await comm.save()

    res.json({
      success: true,
      message: "Join request rejected.",
      data: { id: comm._id.toString(), pendingJoinRequestsCount: comm.joinRequests.length },
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// POST /api/communities/:id/moderators - Add moderator (Owner or Verified Admin ONLY, max 4)
router.post("/:id/moderators", requireAuth, async (req, res) => {
  try {
    const comm = await findCommunityByParam(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const adminOk = await isVerifiedAdmin(req)
    if (comm.createdByWqUserId !== req.user.id && !adminOk) {
      return res.status(403).json({ success: false, message: "Only the community owner or admin can assign moderators." })
    }

    const { targetWqUserId } = req.body
    if (!targetWqUserId) {
      return res.status(400).json({ success: false, message: "targetWqUserId is required." })
    }

    if (targetWqUserId === comm.createdByWqUserId) {
      return res.status(400).json({ success: false, message: "The community owner already has full permissions." })
    }

    comm.moderatorWqUserIds = comm.moderatorWqUserIds || []
    if (comm.moderatorWqUserIds.includes(targetWqUserId)) {
      return res.json({
        success: true,
        message: "User is already a moderator.",
        data: { moderatorWqUserIds: comm.moderatorWqUserIds },
      })
    }

    if (comm.moderatorWqUserIds.length >= 4) {
      return res.status(400).json({ success: false, message: "A community can have at most 4 moderators." })
    }

    comm.moderatorWqUserIds.push(targetWqUserId)
    if (!comm.members.includes(targetWqUserId)) {
      comm.members.push(targetWqUserId)
      comm.memberCount = comm.members.length
    }
    await comm.save()

    res.json({
      success: true,
      message: "Moderator added.",
      data: { moderatorWqUserIds: comm.moderatorWqUserIds, memberCount: comm.memberCount },
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

// DELETE /api/communities/:id/moderators/:targetUserId - Remove moderator (Owner or Verified Admin ONLY)
router.delete("/:id/moderators/:targetUserId", requireAuth, async (req, res) => {
  try {
    const comm = await findCommunityByParam(req.params.id)
    if (!comm) {
      return res.status(404).json({ success: false, message: "Community not found" })
    }

    const adminOk = await isVerifiedAdmin(req)
    if (comm.createdByWqUserId !== req.user.id && !adminOk) {
      return res.status(403).json({ success: false, message: "Only the community owner or admin can remove moderators." })
    }

    const { targetUserId } = req.params
    comm.moderatorWqUserIds = (comm.moderatorWqUserIds || []).filter((id) => id !== targetUserId)
    await comm.save()

    res.json({
      success: true,
      message: "Moderator removed.",
      data: { moderatorWqUserIds: comm.moderatorWqUserIds },
    })
  } catch (err) {
    res.status(500).json({ success: false, message: err.message })
  }
})

export default router
