import React, { useState, useEffect, useRef } from "react"
import { useParams, useNavigate } from "react-router"
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query"
import {
  ArrowLeft, Users, MessageSquare, Send, Smile, Lock, ShieldCheck, Globe,
  MoreVertical, Check, CheckCheck, Loader2, Info, PlusSquare, Heart, Share2,
  Calendar, FileText, UserPlus, PhoneCall, Video, Search, Image as ImageIcon,
  Paperclip, X, Download
} from "lucide-react"
import { communityService, type CommunityChatMessage } from "@/services/community/communityService"
import { nodeApi } from "@/services/api/client"
import { useAuthStore } from "@/stores/auth-store"
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar"
import { Button } from "@/components/ui/button"
import { Badge } from "@/components/ui/badge"
import { Input } from "@/components/ui/input"
import { Card, CardContent } from "@/components/ui/card"
import { Tabs, TabsList, TabsTrigger, TabsContent } from "@/components/ui/tabs"
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogFooter,
} from "@/components/ui/dialog"
import { cn, formatNumber, getInitials } from "@/lib/utils"

const EMOJI_OPTIONS = ["👍", "❤️", "🚀", "💡", "🔥", "👏"]

export default function CommunityDetailPage() {
  const { communityId } = useParams<{ communityId: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { user: authUser, isAuthenticated } = useAuthStore()

  const [activeTab, setActiveTab] = useState<"chat" | "members" | "about" | "requests">("chat")
  const [isPostModalOpen, setIsPostModalOpen] = useState(false)
  const [chatInput, setChatInput] = useState("")
  const [pendingMedia, setPendingMedia] = useState<{ url: string; name: string; kind: "image" | "video" | "file" } | null>(null)
  const [isUploadingMedia, setIsUploadingMedia] = useState(false)
  const [selectedEmojiMsgId, setSelectedEmojiMsgId] = useState<string | null>(null)
  const chatScrollRef = useRef<HTMLDivElement>(null)

  // 1. Fetch community details
  const {
    data: community,
    isLoading: loadingCommunity,
    error: communityError,
  } = useQuery({
    queryKey: ["community-detail", communityId],
    queryFn: () => communityService.getCommunityById(communityId || ""),
    enabled: Boolean(communityId),
    staleTime: 30000,
  })

  // 2. Fetch community group chat messages (WhatsApp style)
  const {
    data: messages = [],
    isLoading: loadingMessages,
    refetch: refetchMessages,
  } = useQuery({
    queryKey: ["community-messages", communityId],
    queryFn: () => communityService.getCommunityMessages(communityId || ""),
    enabled: Boolean(communityId),
    refetchInterval: 3000, // Real-time polling fallback
  })

  // 3. Fetch community posts (dispatches)
  const {
    data: postsData,
    isLoading: loadingPosts,
  } = useQuery({
    queryKey: ["community-posts", communityId],
    queryFn: () => communityService.getFeed(0, 30, { communityId }),
    enabled: Boolean(communityId),
  })

  // Auto-scroll chat to bottom
  useEffect(() => {
    if (chatScrollRef.current) {
      chatScrollRef.current.scrollTop = chatScrollRef.current.scrollHeight
    }
  }, [messages, activeTab])

  // Mutation: Send message
  const sendMessageMutation = useMutation({
    mutationFn: ({ text, mediaUrl }: { text: string; mediaUrl?: string }) =>
      communityService.sendCommunityMessage(communityId || "", text, mediaUrl),
    onSuccess: (newMsg) => {
      setChatInput("")
      setPendingMedia(null)
      setIsPostModalOpen(false)
      queryClient.setQueryData<CommunityChatMessage[]>(["community-messages", communityId], (prev = []) => [
        ...prev,
        newMsg,
      ])
      setTimeout(() => {
        if (chatScrollRef.current) {
          chatScrollRef.current.scrollTop = chatScrollRef.current.scrollHeight
        }
      }, 50)
    },
  })

  // Mutation: React to message
  const reactMutation = useMutation({
    mutationFn: ({ msgId, emoji }: { msgId: string; emoji: string }) =>
      communityService.reactCommunityMessage(communityId || "", msgId, emoji),
    onSuccess: () => {
      setSelectedEmojiMsgId(null)
      refetchMessages()
    },
  })

  // Mutation: Join / Leave community
  const joinMutation = useMutation({
    mutationFn: (isJoined: boolean) =>
      isJoined ? communityService.leaveCommunity(community?.id || "") : communityService.joinCommunity(community?.id || ""),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["community-detail", communityId] })
      queryClient.invalidateQueries({ queryKey: ["community-hubs"] })
    },
  })

  const handleJoinClick = (isJoinedState: boolean) => {
    if (!isAuthenticated || !authUser) {
      navigate("/login")
      return
    }
    joinMutation.mutate(isJoinedState)
  }

  const handleSendMessage = (e: React.FormEvent) => {
    e.preventDefault()
    if (!isAuthenticated || !authUser) {
      navigate("/login")
      return
    }
    if ((!chatInput.trim() && !pendingMedia) || sendMessageMutation.isPending || isUploadingMedia) return
    sendMessageMutation.mutate({
      text: chatInput.trim(),
      mediaUrl: pendingMedia?.url,
    })
  }

  const isJoined = Boolean(community?.isJoined || community?.isOwner)
  const isOwner = Boolean(community?.isOwner)
  const isModerator = Boolean((community as any)?.isModerator)
  const isAdmin = authUser?.role === "ADMIN" || (authUser as any)?.primaryRole === "ADMIN"
  const canModerate = Boolean(isOwner || isModerator || isAdmin)
  const moderatorIds: string[] = (community as any)?.moderatorWqUserIds || []
  const [selectedModUserId, setSelectedModUserId] = useState("")
  const [modError, setModError] = useState("")

  const { data: joinRequests = [], refetch: refetchJoinRequests } = useQuery({
    queryKey: ["community-join-requests", community?.id],
    queryFn: () => communityService.getJoinRequests(community?.id || ""),
    enabled: Boolean(canModerate && community?.id),
  })

  const { data: allMembersList = [] } = useQuery({
    queryKey: ["community-members-lookup"],
    queryFn: () => communityService.getMembers("all", ""),
    enabled: Boolean(community?.id),
    staleTime: 60000,
  })

  const memberDetails: Array<{ wqUserId: string; name: string; username: string; avatarUrl?: string }> =
    (community as any)?.memberDetails || []

  const findMemberInfo = (userId: string) => {
    const fromDetails = memberDetails.find((m) => m.wqUserId === userId)
    if (fromDetails) return fromDetails
    const fromList = allMembersList.find((m) => m.wqUserId === userId || m.id === userId)
    if (fromList) return fromList
    return null
  }

  const getMemberLabel = (userId: string) => {
    const found = findMemberInfo(userId)
    if (!found) return userId
    return found.username ? `${found.name} (@${found.username})` : found.name
  }

  const approveRequestMutation = useMutation({
    mutationFn: (targetUserId: string) =>
      communityService.approveJoinRequest(community?.id || "", targetUserId),
    onSuccess: () => {
      refetchJoinRequests()
      queryClient.invalidateQueries({ queryKey: ["community-detail", communityId] })
      queryClient.invalidateQueries({ queryKey: ["community-hubs"] })
    },
  })

  const rejectRequestMutation = useMutation({
    mutationFn: (targetUserId: string) =>
      communityService.rejectJoinRequest(community?.id || "", targetUserId),
    onSuccess: () => {
      refetchJoinRequests()
      queryClient.invalidateQueries({ queryKey: ["community-detail", communityId] })
    },
  })

  const addModeratorMutation = useMutation({
    mutationFn: (targetWqUserId: string) =>
      communityService.addCommunityModerator(community?.id || "", targetWqUserId),
    onSuccess: () => {
      setSelectedModUserId("")
      setModError("")
      queryClient.invalidateQueries({ queryKey: ["community-detail", communityId] })
    },
    onError: (err: any) => {
      setModError(err?.response?.data?.message || err?.message || "Failed to add moderator")
    },
  })

  const removeModeratorMutation = useMutation({
    mutationFn: (targetUserId: string) =>
      communityService.removeCommunityModerator(community?.id || "", targetUserId),
    onSuccess: () => {
      setModError("")
      queryClient.invalidateQueries({ queryKey: ["community-detail", communityId] })
    },
  })

  if (loadingCommunity) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50 dark:bg-[#0B0D0E]">
        <Loader2 className="h-8 w-8 animate-spin text-emerald-500" />
      </div>
    )
  }

  if (communityError || !community) {
    const isPrivateRestricted =
      (communityError as { response?: { status?: number } } | null)?.response?.status === 403

    if (isPrivateRestricted) {
      return (
        <div className="min-h-screen flex flex-col items-center justify-center p-6 bg-slate-50 dark:bg-[#0B0D0E]">
          <Card className="w-full max-w-md border-slate-200 dark:border-white/10 bg-white dark:bg-[#121417] shadow-sm">
            <CardContent className="p-6 text-center space-y-4">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-amber-500/10 text-amber-600 dark:text-amber-400">
                <Lock className="h-6 w-6" />
              </div>
              <div className="space-y-1.5">
                <h2 className="text-lg font-bold text-slate-900 dark:text-white">
                  Private Community — Access Restricted
                </h2>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  This community hub is private. You must be a member or have an invitation to view its discussions.
                </p>
              </div>
              <Button
                onClick={() => navigate("/community")}
                className="bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold"
              >
                <ArrowLeft className="h-3.5 w-3.5 mr-1.5" /> Back to Community
              </Button>
            </CardContent>
          </Card>
        </div>
      )
    }

    return (
      <div className="min-h-screen flex flex-col items-center justify-center p-6 bg-slate-50 dark:bg-[#0B0D0E] text-center space-y-4">
        <Users className="h-12 w-12 text-slate-400" />
        <h2 className="text-xl font-bold text-slate-900 dark:text-white">Community Hub Not Found</h2>
        <p className="text-xs text-slate-500 max-w-sm">The requested community within the White Quantex network does not exist or has been archived.</p>
        <Button onClick={() => navigate("/community")} className="bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold">
          <ArrowLeft className="h-3.5 w-3.5 mr-1.5" /> Back to Communities
        </Button>
      </div>
    )
  }

  return (
    <div className="h-[calc(100dvh-4rem)] overflow-hidden bg-slate-50 dark:bg-black text-slate-900 dark:text-slate-100 flex flex-col">
      <Tabs value={activeTab} onValueChange={(val: any) => setActiveTab(val)} className="flex-1 flex flex-col min-h-0">
      {/* ── Top Bar Header (Group Header + Tabs near Community Name) ── */}
      <header className="sticky top-0 z-40 bg-white/95 dark:bg-black/95 backdrop-blur-md border-b border-slate-200 dark:border-zinc-800/80 px-4 py-2.5 flex flex-wrap items-center justify-between gap-3 shadow-xs">
        <div className="flex items-center gap-3 min-w-0 flex-wrap">
          <button
            onClick={() => navigate("/community?tab=communities")}
            className="p-1.5 rounded-lg text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-zinc-800 cursor-pointer transition-colors shrink-0"
            title="Back to Community"
          >
            <ArrowLeft className="h-4 w-4" />
          </button>

          <Avatar className="h-10 w-10 rounded-full ring-2 ring-emerald-500/20 shrink-0">
            {community.iconUrl ? <AvatarImage src={community.iconUrl} alt={community.name} /> : null}
            <AvatarFallback className="bg-emerald-600 text-white font-black text-sm">
              {getInitials(community.name)}
            </AvatarFallback>
          </Avatar>

          <div className="min-w-0">
            <div className="flex items-center gap-2 flex-wrap">
              <h1 className="text-sm font-bold text-slate-900 dark:text-white truncate">
                {community.name}
              </h1>
              {community.isPrivate ? (
                <Badge variant="outline" className="text-[10px] bg-rose-500/10 text-rose-600 dark:text-rose-400 border-rose-500/30 font-bold py-0 gap-1">
                  <Lock className="h-2.5 w-2.5" /> Private Group
                </Badge>
              ) : (
                <Badge variant="outline" className="text-[10px] bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/30 font-bold py-0 gap-1">
                  <Globe className="h-2.5 w-2.5" /> Public Group
                </Badge>
              )}
            </div>
            <p className="text-[11px] text-slate-500 dark:text-slate-400 truncate flex items-center gap-1.5 mt-0.5">
              <span>{formatNumber(community.memberCount || 1)} members</span>
              <span>•</span>
              <span className="text-emerald-600 dark:text-emerald-400 font-medium">Group within White Quantex</span>
            </p>
          </div>

          <TabsList className="bg-slate-100 dark:bg-[#14181d] dark:border dark:border-zinc-800/80 p-1 rounded-xl ml-1">
            <TabsTrigger value="chat" className="text-xs font-bold rounded-lg py-1.5 px-3 flex items-center gap-1.5">
              <MessageSquare className="h-3.5 w-3.5" /> Chat & Posts
            </TabsTrigger>
            <TabsTrigger value="members" className="text-xs font-bold rounded-lg py-1.5 px-3 flex items-center gap-1.5">
              <Users className="h-3.5 w-3.5" /> Members ({community.memberCount || 1})
            </TabsTrigger>
            {canModerate && (
              <TabsTrigger value="requests" className="text-xs font-bold rounded-lg py-1.5 px-3 flex items-center gap-1.5">
                <ShieldCheck className="h-3.5 w-3.5" /> Requests & Mods
                {joinRequests.length > 0 && (
                  <Badge className="ml-1 h-4 px-1.5 text-[10px] bg-emerald-600 text-white border-none">
                    {joinRequests.length}
                  </Badge>
                )}
              </TabsTrigger>
            )}
            <TabsTrigger value="about" className="text-xs font-bold rounded-lg py-1.5 px-3 flex items-center gap-1.5">
              <Info className="h-3.5 w-3.5" /> Guidelines & About
            </TabsTrigger>
          </TabsList>

          <Button
            size="sm"
            variant={isJoined ? "outline" : "default"}
            onClick={() => handleJoinClick(Boolean(isJoined))}
            disabled={joinMutation.isPending}
            className={cn(
              "h-8 px-3 text-xs font-bold rounded-lg cursor-pointer transition-all shrink-0",
              isOwner
                ? "border-amber-500/30 text-amber-600 dark:text-amber-400 bg-amber-500/5 cursor-default"
                : isJoined
                ? "border-slate-200 dark:border-zinc-800 text-slate-700 dark:text-slate-300"
                : "bg-emerald-600 hover:bg-emerald-700 text-white"
            )}
          >
            {isOwner ? "Owner" : isJoined ? "Joined Group" : "+ Join Group"}
          </Button>
        </div>
      </header>

      {/* ── Main Container: Community Feed & Hub Tabs ── */}
      <div className="flex-1 max-w-4xl w-full mx-auto p-3 sm:p-5 flex flex-col min-h-0">
          {/* ── TAB 1: PUBLIC-FEED STYLE COMMUNITY POSTS & MESSAGES ── */}
          <TabsContent value="chat" className="flex-1 flex flex-col min-h-0">
            <div className="flex-1 flex flex-col overflow-hidden relative">
              {/* Top Post Button or Join Prompt */}
              {isJoined ? (
                <div className="mb-3 flex items-center justify-between gap-2 shrink-0">
                  <Button
                    type="button"
                    onClick={() => setIsPostModalOpen(true)}
                    className="h-9 px-4 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold gap-1.5 cursor-pointer shadow-xs"
                  >
                    <PlusSquare className="h-4 w-4" />
                    <span>Post</span>
                  </Button>
                </div>
              ) : (
                <div className="p-3.5 sm:p-4 mb-3 bg-slate-100/90 dark:bg-[#121517]/90 border border-slate-200 dark:border-zinc-800 rounded-xl flex flex-col sm:flex-row items-center justify-between gap-3 text-center sm:text-left shrink-0">
                  <div className="flex items-center gap-2.5">
                    <div className="h-8 w-8 rounded-full bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 flex items-center justify-center shrink-0">
                      <Lock className="h-4 w-4" />
                    </div>
                    <div>
                      <p className="text-xs font-bold text-slate-800 dark:text-slate-200">
                        Join this community to post
                      </p>
                      <p className="text-[11px] text-slate-500 dark:text-slate-400">
                        Only joined members can post messages, photos, videos, and files in #{community.name}.
                      </p>
                    </div>
                  </div>
                  <Button
                    onClick={() => handleJoinClick(false)}
                    disabled={joinMutation.isPending}
                    className="h-9 px-5 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold gap-1.5 cursor-pointer shrink-0 shadow-xs"
                  >
                    <UserPlus className="h-3.5 w-3.5" />
                    <span>Join Community</span>
                  </Button>
                </div>
              )}

              {/* Community Feed List */}
              <div ref={chatScrollRef} className="flex-1 overflow-y-auto px-1 py-2 space-y-3.5">
                {loadingMessages ? (
                  <div className="flex flex-col items-center justify-center py-12 gap-2 text-slate-400">
                    <Loader2 className="h-6 w-6 animate-spin text-emerald-500" />
                    <span className="text-xs">Loading community feed...</span>
                  </div>
                ) : messages.length === 0 ? (
                  <div className="flex flex-col items-center justify-center py-16 text-center space-y-2">
                    <MessageSquare className="h-10 w-10 text-slate-400" />
                    <h3 className="text-sm font-bold text-slate-800 dark:text-slate-200">No community posts yet</h3>
                    <p className="text-xs text-slate-400 max-w-sm">Share a message, photo, video, or file to start the {community.name} feed!</p>
                  </div>
                ) : (
                  [...messages].reverse().map((msg) => {
                    const msgTime = new Date(msg.createdAt).toLocaleString([], { month: "short", day: "numeric", hour: "2-digit", minute: "2-digit" })

                    return (
                      <Card
                        key={msg.id}
                        className="group rounded-xl border border-slate-200 dark:border-zinc-800/90 bg-white dark:bg-[#121212] p-4 shadow-xs space-y-3"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex items-center gap-2.5 min-w-0">
                            <Avatar
                              onClick={() =>
                                navigate(`/profile/${encodeURIComponent(msg.senderUsername || msg.senderWqUserId)}`)
                              }
                              className="h-9 w-9 rounded-full shrink-0 cursor-pointer hover:ring-2 hover:ring-emerald-500/50 transition-all"
                            >
                              {msg.senderAvatarUrl ? <AvatarImage src={msg.senderAvatarUrl} alt={msg.senderName} /> : null}
                              <AvatarFallback className="text-[11px] bg-slate-900 text-white font-bold">
                                {getInitials(msg.senderName)}
                              </AvatarFallback>
                            </Avatar>
                            <div className="min-w-0">
                              <button
                                type="button"
                                onClick={() =>
                                  navigate(`/profile/${encodeURIComponent(msg.senderUsername || msg.senderWqUserId)}`)
                                }
                                className="font-bold text-xs text-slate-900 dark:text-white flex items-center gap-1.5 hover:underline cursor-pointer text-left truncate"
                              >
                                <span>{msg.senderName}</span>
                                {msg.senderUsername && (
                                  <span className="text-[11px] font-normal text-slate-500 dark:text-slate-400">@{msg.senderUsername}</span>
                                )}
                              </button>
                              <p className="text-[10px] text-slate-400">{msgTime}</p>
                            </div>
                          </div>

                          <div className="flex items-center gap-1 shrink-0">
                            <button
                              type="button"
                              onClick={() => {
                                if (!isAuthenticated || !authUser) {
                                  navigate("/login")
                                  return
                                }
                                setSelectedEmojiMsgId(selectedEmojiMsgId === msg.id ? null : msg.id)
                              }}
                              className="p-1.5 rounded-full bg-slate-100 dark:bg-zinc-800 text-slate-500 hover:text-emerald-500 cursor-pointer transition-colors"
                              title="Add Reaction"
                            >
                              <Smile className="h-3.5 w-3.5" />
                            </button>
                          </div>
                        </div>

                        {selectedEmojiMsgId === msg.id && (
                          <div className="flex items-center bg-slate-50 dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 rounded-full px-2 py-1 w-fit gap-1.5">
                            {EMOJI_OPTIONS.map((em) => (
                              <button
                                key={em}
                                type="button"
                                onClick={() => {
                                  if (!isAuthenticated || !authUser) {
                                    navigate("/login")
                                    return
                                  }
                                  reactMutation.mutate({ msgId: msg.id, emoji: em })
                                }}
                                className="hover:scale-125 transition-transform text-xs p-0.5 cursor-pointer"
                              >
                                {em}
                              </button>
                            ))}
                          </div>
                        )}

                        {msg.content && (
                          <p className="whitespace-pre-wrap leading-relaxed text-[13px] text-slate-800 dark:text-slate-200">{msg.content}</p>
                        )}

                        {msg.mediaUrl && (() => {
                          const url = msg.mediaUrl
                          const isVideo = /\.(mp4|webm|ogg|mov)(\?|$)/i.test(url) || url.includes("type=video")
                          const isImage = /\.(png|jpe?g|gif|webp|bmp|svg)(\?|$)/i.test(url) || url.includes("type=image")
                          let fileName = "Attachment"
                          try {
                            const parsed = new URL(url, "http://localhost")
                            const n = parsed.searchParams.get("name")
                            if (n) fileName = n
                          } catch {}

                          if (isVideo) {
                            return (
                              <div className="relative overflow-hidden rounded-xl border border-slate-200 dark:border-zinc-800 bg-black">
                                <video
                                  src={url}
                                  controls
                                  playsInline
                                  preload="metadata"
                                  className="w-full max-h-96 rounded-xl bg-black"
                                />
                              </div>
                            )
                          }
                          if (isImage) {
                            return (
                              <div className="relative overflow-hidden rounded-xl border border-slate-200 dark:border-zinc-800 bg-black/5">
                                <img
                                  src={url}
                                  alt="Attachment"
                                  className="w-full max-h-96 object-cover rounded-xl"
                                />
                              </div>
                            )
                          }
                          return (
                            <a
                              href={url}
                              target="_blank"
                              rel="noopener noreferrer"
                              download={fileName}
                              className="flex items-center gap-2.5 px-3.5 py-2.5 rounded-xl bg-slate-100 dark:bg-zinc-900 hover:bg-slate-200/70 dark:hover:bg-zinc-800 border border-slate-200 dark:border-zinc-800 text-xs font-medium transition-colors"
                            >
                              <FileText className="h-4 w-4 shrink-0 text-emerald-500" />
                              <span className="truncate flex-1">{fileName}</span>
                              <Download className="h-3.5 w-3.5 shrink-0 opacity-80" />
                            </a>
                          )
                        })()}

                        {msg.reactions && msg.reactions.length > 0 && (
                          <div className="flex items-center gap-1.5 flex-wrap pt-2 border-t border-slate-100 dark:border-zinc-800/80">
                            {msg.reactions.map((r, ri) => (
                              <span key={ri} className="px-2 py-0.5 rounded-full text-[11px] bg-slate-100 dark:bg-zinc-800 font-semibold">
                                {r.emoji}
                              </span>
                            ))}
                          </div>
                        )}
                      </Card>
                    )
                  })
                )}
              </div>
            </div>
          </TabsContent>

          {/* ── TAB 2: MEMBERS ── */}
          <TabsContent value="members" className="space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-xs font-bold uppercase tracking-wider text-slate-400">
                Verified Community Members ({community.memberCount || 1})
              </h3>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-3">
              {/* Owner Card */}
              <div
                onClick={() =>
                  navigate(`/profile/${encodeURIComponent((community as any).ownerUsername || community.createdBy)}`)
                }
                className="p-3.5 rounded-xl border border-amber-500/30 bg-amber-500/5 flex items-center justify-between gap-3 cursor-pointer hover:border-amber-500/60 transition-colors"
              >
                <div className="flex items-center gap-2.5 min-w-0">
                  <Avatar className="h-9 w-9 rounded-full ring-2 ring-amber-500/30">
                    <AvatarFallback className="bg-amber-600 text-white font-bold text-xs">
                      {getInitials(community.ownerName || "Owner")}
                    </AvatarFallback>
                  </Avatar>
                  <div className="min-w-0">
                    <span className="text-xs font-bold text-slate-900 dark:text-white truncate block">
                      {community.ownerName || "Community Lead"}
                    </span>
                    <span className="text-[10px] font-mono text-amber-600 dark:text-amber-400 font-semibold block">
                      Group Founder / Admin
                    </span>
                  </div>
                </div>
                <Badge className="text-[9px] bg-amber-500/20 text-amber-600 dark:text-amber-400 border border-amber-500/40 uppercase font-extrabold">
                  Admin
                </Badge>
              </div>

              {/* Actual Community Members (excluding owner) */}
              {(community.members || [])
                .filter(
                  (mId: string, idx: number, arr: string[]) =>
                    arr.indexOf(mId) === idx &&
                    mId !== community.createdBy &&
                    mId !== (community as any).ownerId &&
                    !(isOwner && mId === authUser?.id)
                )
                .map((mId: string) => {
                  const found = findMemberInfo(mId)
                  const memberName = found?.name || (mId === authUser?.id ? authUser?.displayName : "") || mId
                  const memberUsername = found?.username || ""
                  const isMod = moderatorIds.includes(mId)

                  return (
                    <div
                      key={mId}
                      onClick={() =>
                        navigate(`/profile/${encodeURIComponent(memberUsername || mId)}`)
                      }
                      className="p-3.5 rounded-xl border border-slate-200 dark:border-zinc-800 bg-slate-50/60 dark:bg-zinc-900/60 flex items-center justify-between gap-3 cursor-pointer hover:border-emerald-500/40 transition-colors"
                    >
                      <div className="flex items-center gap-2.5 min-w-0">
                        <Avatar className="h-9 w-9 rounded-full">
                          {found?.avatarUrl ? <AvatarImage src={found.avatarUrl} alt={memberName} /> : null}
                          <AvatarFallback className="bg-emerald-600 text-white font-bold text-xs">
                            {getInitials(memberName)}
                          </AvatarFallback>
                        </Avatar>
                        <div className="min-w-0">
                          <span className="text-xs font-bold text-slate-900 dark:text-white truncate block">
                            {memberName}
                          </span>
                          <span className="text-[10px] text-slate-400 truncate block">
                            {memberUsername ? `@${memberUsername}` : isMod ? "Moderator" : "Active Member"}
                          </span>
                        </div>
                      </div>
                      <Badge
                        className={cn(
                          "text-[9px] uppercase font-extrabold",
                          isMod
                            ? "bg-indigo-500/15 text-indigo-600 dark:text-indigo-400 border border-indigo-500/30"
                            : "bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border border-emerald-500/30"
                        )}
                      >
                        {isMod ? "Moderator" : "Active"}
                      </Badge>
                    </div>
                  )
                })}
            </div>
          </TabsContent>

          {/* ── TAB 4: GUIDELINES & ABOUT ── */}
          <TabsContent value="about" className="space-y-4">
            <Card className="rounded-2xl border border-slate-200 dark:border-zinc-800 bg-white dark:bg-[#121517] p-5 space-y-4">
              <div>
                <h3 className="text-xs font-bold uppercase tracking-wider text-slate-400 mb-1">About This Community Circle</h3>
                <p className="text-xs text-slate-700 dark:text-slate-300 leading-relaxed">{community.description}</p>
              </div>

              <div className="pt-3 border-t border-slate-100 dark:border-zinc-800 space-y-2">
                <h3 className="text-xs font-bold uppercase tracking-wider text-slate-400">Community Rules & Protocols</h3>
                <ul className="space-y-1.5 text-xs text-slate-600 dark:text-slate-300">
                  {(community.rules && community.rules.length > 0 ? community.rules : [
                    "Professional decorum required across all posts and group chats.",
                    "No solicitation outside secondary and venture equity covenants.",
                    "Protected and private access controls must be respected.",
                  ]).map((r: any, idx: number) => (
                    <li key={idx} className="flex items-start gap-2">
                      <span className="text-emerald-500 font-bold">•</span>
                      <span>{typeof r === "string" ? r : r.title || r.description}</span>
                    </li>
                  ))}
                </ul>
              </div>
            </Card>
          </TabsContent>

          {/* ── 5. Join Requests & Moderators Tab (Moderator / Owner / Admin) ── */}
          {canModerate && (
            <TabsContent value="requests" className="flex-1 space-y-4">
              {/* Pending Join Requests */}
              <Card className="rounded-2xl border-slate-200 dark:border-zinc-800 bg-white dark:bg-[#121517] p-5 space-y-4 shadow-xs">
                <div className="flex items-center justify-between">
                  <div>
                    <h3 className="text-sm font-bold text-slate-900 dark:text-white">
                      Pending Join Requests ({joinRequests.length})
                    </h3>
                    <p className="text-[11px] text-slate-500 dark:text-slate-400">
                      Only community moderators, the owner, or platform admins can accept or reject requests.
                    </p>
                  </div>
                </div>

                {joinRequests.length === 0 ? (
                  <p className="text-xs text-slate-400 py-4 text-center">No pending join requests.</p>
                ) : (
                  <div className="space-y-2.5">
                    {joinRequests.map((reqItem) => (
                      <div
                        key={reqItem.wqUserId}
                        className="flex items-center justify-between gap-3 p-3 rounded-xl border border-slate-100 dark:border-zinc-800 bg-slate-50/70 dark:bg-zinc-900/50"
                      >
                        <div className="flex items-center gap-3 min-w-0">
                          <Avatar className="h-9 w-9 shrink-0">
                            {reqItem.avatarUrl ? <AvatarImage src={reqItem.avatarUrl} alt={reqItem.name} /> : null}
                            <AvatarFallback className="bg-emerald-600 text-white text-xs font-bold">
                              {getInitials(reqItem.name || reqItem.username || "U")}
                            </AvatarFallback>
                          </Avatar>
                          <div className="min-w-0">
                            <p className="text-xs font-bold text-slate-900 dark:text-white truncate">
                              {reqItem.name || reqItem.username || reqItem.wqUserId}
                            </p>
                            <p className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                              @{reqItem.username || reqItem.wqUserId}
                            </p>
                          </div>
                        </div>
                        <div className="flex items-center gap-2 shrink-0">
                          <Button
                            size="sm"
                            onClick={() => approveRequestMutation.mutate(reqItem.wqUserId)}
                            disabled={approveRequestMutation.isPending || rejectRequestMutation.isPending}
                            className="h-7 px-3 text-[11px] font-bold bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg cursor-pointer"
                          >
                            Accept
                          </Button>
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => rejectRequestMutation.mutate(reqItem.wqUserId)}
                            disabled={approveRequestMutation.isPending || rejectRequestMutation.isPending}
                            className="h-7 px-3 text-[11px] font-bold border-rose-500/30 text-rose-600 dark:text-rose-400 hover:bg-rose-500/10 rounded-lg cursor-pointer"
                          >
                            Reject
                          </Button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </Card>

              {/* Moderators Management (Max 4, Owner / Admin Only) */}
              <Card className="rounded-2xl border-slate-200 dark:border-zinc-800 bg-white dark:bg-[#121517] p-5 space-y-4 shadow-xs">
                <div className="flex items-center justify-between">
                  <div>
                    <h3 className="text-sm font-bold text-slate-900 dark:text-white">
                      Community Moderators ({moderatorIds.length} / 4)
                    </h3>
                    <p className="text-[11px] text-slate-500 dark:text-slate-400">
                      Up to 4 moderators per community. Only the community owner or admin can assign or remove moderators.
                    </p>
                  </div>
                </div>

                {modError && (
                  <p className="text-xs font-semibold text-rose-600 dark:text-rose-400">{modError}</p>
                )}

                {moderatorIds.length === 0 ? (
                  <p className="text-xs text-slate-400 py-2">No moderators assigned yet.</p>
                ) : (
                  <div className="space-y-2">
                    {moderatorIds.map((modId) => (
                      <div
                        key={modId}
                        className="flex items-center justify-between gap-3 p-2.5 rounded-xl border border-slate-100 dark:border-zinc-800 bg-slate-50/60 dark:bg-zinc-900/40"
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          <Badge className="bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border border-emerald-500/30 text-[10px] font-bold">
                            Moderator
                          </Badge>
                          <span className="text-xs font-semibold text-slate-700 dark:text-slate-300 truncate">{getMemberLabel(modId)}</span>
                        </div>
                        {(isOwner || isAdmin) && (
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => removeModeratorMutation.mutate(modId)}
                            disabled={removeModeratorMutation.isPending}
                            className="h-7 px-2.5 text-[11px] font-bold border-rose-500/30 text-rose-600 dark:text-rose-400 hover:bg-rose-500/10 rounded-lg cursor-pointer"
                          >
                            Remove
                          </Button>
                        )}
                      </div>
                    ))}
                  </div>
                )}

                {(isOwner || isAdmin) && (
                  <div className="pt-2 border-t border-slate-100 dark:border-zinc-800 flex items-center gap-2">
                    <select
                      value={selectedModUserId}
                      onChange={(e) => setSelectedModUserId(e.target.value)}
                      disabled={moderatorIds.length >= 4}
                      className="flex-1 h-8 text-xs bg-slate-50 dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 text-slate-900 dark:text-white rounded-lg px-2.5"
                    >
                      <option value="">
                        {moderatorIds.length >= 4 ? "Maximum 4 moderators reached" : "Select a member to make moderator..."}
                      </option>
                      {(community.members || [])
                        .filter((mId: string) => mId !== community.createdBy && !moderatorIds.includes(mId))
                        .map((mId: string) => (
                          <option key={mId} value={mId}>
                            {getMemberLabel(mId)}
                          </option>
                        ))}
                    </select>
                    <Button
                      size="sm"
                      disabled={!selectedModUserId || moderatorIds.length >= 4 || addModeratorMutation.isPending}
                      onClick={() => addModeratorMutation.mutate(selectedModUserId)}
                      className="h-8 px-3 text-xs font-bold bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg cursor-pointer"
                    >
                      Add Moderator
                    </Button>
                  </div>
                )}
              </Card>
            </TabsContent>
          )}
      </div>
      </Tabs>

      {/* Community Post Popup Modal */}
      <Dialog open={isPostModalOpen} onOpenChange={setIsPostModalOpen}>
        <DialogContent className="sm:max-w-lg bg-white dark:bg-[#111315] border-slate-200 dark:border-zinc-800 rounded-2xl">
          <DialogHeader>
            <DialogTitle className="text-base font-bold text-slate-900 dark:text-white flex items-center gap-2">
              <PlusSquare className="h-4 w-4 text-emerald-500" />
              Post in {community.name}
            </DialogTitle>
          </DialogHeader>

          <form onSubmit={handleSendMessage} className="space-y-4">
            <textarea
              rows={4}
              value={chatInput}
              onChange={(e) => setChatInput(e.target.value)}
              placeholder={`Share a message, update, photo, video, or file in #${community.name}...`}
              className="w-full p-3 text-xs rounded-xl border border-slate-200 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-900 text-slate-900 dark:text-white focus:outline-none focus:ring-1 focus:ring-emerald-500 resize-none"
            />

            <div className="space-y-2">
              <div className="flex items-center gap-2">
                <label
                  className={cn(
                    "h-9 px-3 inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold cursor-pointer shrink-0 transition-colors",
                    isUploadingMedia && "opacity-70 cursor-wait"
                  )}
                >
                  {isUploadingMedia ? (
                    <>
                      <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      <span>Uploading...</span>
                    </>
                  ) : (
                    <>
                      <Paperclip className="h-3.5 w-3.5" />
                      <span>{pendingMedia ? "Change Photo / Video / File" : "Upload Photo / Video / File"}</span>
                    </>
                  )}
                  <input
                    type="file"
                    disabled={isUploadingMedia}
                    className="hidden"
                    onChange={async (e) => {
                      const file = e.target.files?.[0]
                      e.target.value = ""
                      if (!file) return
                      setIsUploadingMedia(true)
                      try {
                        const formData = new FormData()
                        formData.append("file", file)
                        const { data: json } = await nodeApi.post("/media/upload", formData, {
                          headers: { "Content-Type": "multipart/form-data" },
                        })
                        if (!json?.success || !json?.data?.proxyUrl) {
                          throw new Error(json?.message || "Upload failed")
                        }
                        const kind: "image" | "video" | "file" = file.type.startsWith("video/")
                          ? "video"
                          : file.type.startsWith("image/")
                          ? "image"
                          : "file"
                        const taggedUrl = `${json.data.proxyUrl}?type=${kind}&name=${encodeURIComponent(file.name)}`
                        setPendingMedia({ url: taggedUrl, name: file.name, kind })
                      } catch (err: any) {
                        alert(err?.message || "Failed to upload attachment to Google Drive.")
                      } finally {
                        setIsUploadingMedia(false)
                      }
                    }}
                  />
                </label>

                {pendingMedia && !isUploadingMedia && (
                  <button
                    type="button"
                    onClick={() => setPendingMedia(null)}
                    className="h-9 px-2.5 rounded-xl border border-slate-200 dark:border-zinc-800 text-xs font-semibold text-rose-500 hover:bg-rose-500/10 cursor-pointer"
                  >
                    Remove
                  </button>
                )}
              </div>

              {pendingMedia && (
                <p className="text-[11px] font-medium text-emerald-500 truncate">
                  Attached ({pendingMedia.kind}): {pendingMedia.name}
                </p>
              )}
              {isUploadingMedia && (
                <div className="flex items-center gap-2 text-[11px] text-emerald-500 font-medium animate-pulse">
                  <Loader2 className="h-3 w-3 animate-spin" />
                  <span>Uploading media to Google Drive, please wait...</span>
                </div>
              )}
            </div>

            <DialogFooter className="gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => setIsPostModalOpen(false)}
                className="text-xs rounded-xl cursor-pointer"
              >
                Cancel
              </Button>
              <Button
                type="submit"
                disabled={(!chatInput.trim() && !pendingMedia) || sendMessageMutation.isPending || isUploadingMedia}
                className="text-xs font-bold rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white cursor-pointer disabled:opacity-60 gap-1.5"
              >
                <Send className="h-3.5 w-3.5" />
                <span>{sendMessageMutation.isPending ? "Posting..." : "Post"}</span>
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  )
}
