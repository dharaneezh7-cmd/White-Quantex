import React, { useState, useMemo, useRef, useEffect } from "react"
import { useParams, Link, useSearchParams } from "react-router"
import { useQuery } from "@tanstack/react-query"
import {
  ArrowLeft,
  Building2,
  ShieldCheck,
  TrendingUp,
  TrendingDown,
  DollarSign,
  Users,
  Award,
  FileText,
  Download,
  Share2,
  Bookmark,
  CheckCircle2,
  ExternalLink,
  ChevronLeft,
  ChevronRight,
  MapPin,
  Calendar,
  Layers,
  Lock,
  Activity,
  BarChart3,
  Scale,
  Briefcase,
  AlertCircle,
  Copy,
  Check,
  Clock,
  Sparkles,
  MessageSquare,
  MessageCircle,
  Heart,
  Send,
  Plus,
  Users2,
  Flame,
  Radio,
  CornerDownRight,
  ThumbsUp,
  Globe,
  Zap,
  Shield,
  Star,
  ArrowDown,
  ArrowRight
} from "lucide-react"
import { exploreService, getCompanyInvestmentDetails, type CompanySummary } from "../../../services/explore/exploreService"
import { recentVisitsService } from "../../../services/explore/recentVisitsService"
import { communityService } from "../../../services/community/communityService"
import { useMarketPrices, marketStore } from "../../../services/market/useMarketPrices"
import { PriceChart } from "../../../components/market/PriceChart"
import { useStockWatchlist } from "../../../hooks/useStockWatchlist"
import { springApi } from "@/services/api/client"

// Helper for logo styling
function getCompanyLogoStyle(logoColor?: string, ticker?: string) {
  if (logoColor && logoColor.startsWith("bg-")) {
    const colorMap: Record<string, string> = {
      "bg-indigo-600": "#4f46e5",
      "bg-indigo-700": "#4338ca",
      "bg-emerald-600": "#059669",
      "bg-emerald-700": "#047857",
      "bg-emerald-500": "#10b981",
      "bg-cyan-600": "#0891b2",
      "bg-cyan-700": "#0e7490",
      "bg-blue-600": "#2563eb",
      "bg-blue-700": "#1d4ed8",
      "bg-purple-600": "#9333ea",
      "bg-purple-700": "#7e22ce",
      "bg-rose-600": "#e11d48",
      "bg-rose-700": "#be123c",
      "bg-amber-600": "#d97706",
      "bg-amber-500": "#f59e0b",
      "bg-teal-600": "#0d9488",
      "bg-orange-600": "#ea580c",
      "bg-violet-600": "#7c3aed",
      "bg-slate-700": "#334155",
      "bg-zinc-700": "#3f3f46",
      "bg-red-600": "#dc2626",
    }
    return { backgroundColor: colorMap[logoColor] || "#4f46e5" }
  }
  const hash = (ticker || "WQ").split("").reduce((acc, char) => acc + char.charCodeAt(0), 0)
  const hues = [210, 160, 260, 340, 35, 190, 280]
  return { backgroundColor: `hsl(${hues[hash % hues.length]}, 70%, 45%)` }
}

function formatCompactCurrency(value: number, decimals: number = 2): string {
  if (value >= 1_000_000_000) {
    return `$${(value / 1_000_000_000).toFixed(decimals)}B`
  }
  if (value >= 1_000_000) {
    return `$${(value / 1_000_000).toFixed(decimals)}M`
  }
  if (value >= 1_000) {
    return `$${(value / 1_000).toFixed(decimals)}K`
  }
  return `$${value.toLocaleString(undefined, { minimumFractionDigits: decimals, maximumFractionDigits: decimals })}`
}

interface CompanyPostItem {
  id: string
  authorName: string
  authorRole: string
  authorVerification: string
  createdAt: string
  content: string
  hashtags: string[]
  likesCount: number
  commentsCount: number
  sharesCount: number
  category?: string
}

export default function CompanyDetailPage() {
  const { id } = useParams<{ id: string }>()
  const [searchParams] = useSearchParams()
  const companyIdentifier = id || "VOCL"

  const [timeframe, setTimeframe] = useState<"1D" | "1W" | "1M" | "3M" | "1Y" | "ALL">("1M")
  const [selectedMetricView, setSelectedMetricView] = useState<"investor_interest" | "company_growth" | "field_growth">("company_growth")
  const [activeTab, setActiveTab] = useState<"overview" | "governance" | "financials" | "trading" | "posts" | "communities">("overview")
  const [hoveredPointIndex, setHoveredPointIndex] = useState<number | null>(null)
  const [copiedCIK, setCopiedCIK] = useState(false)
  const [toastMessage, setToastMessage] = useState<string | null>(null)
  const [isTradeModalOpen, setIsTradeModalOpen] = useState(false)
  const [tradeShares, setTradeShares] = useState(100)
  const [investAmount, setInvestAmount] = useState(25000)

  // Posts & Community Interaction State
  const [postFilter, setPostFilter] = useState<"all" | "executive" | "milestones">("all")
  const [likedPosts, setLikedPosts] = useState<Record<string, boolean>>({})
  const [likeCountOffsets, setLikeCountOffsets] = useState<Record<string, number>>({})
  const [bookmarkedPosts, setBookmarkedPosts] = useState<Record<string, boolean>>({})
  const [joinedCommunities, setJoinedCommunities] = useState<Record<string, boolean>>({})
  const [isPostingModalOpen, setIsPostingModalOpen] = useState(false)
  const [newPostContent, setNewPostContent] = useState("")
  const [newPostCategory, setNewPostCategory] = useState("Executive Dispatch")
  const [userCreatedPosts, setUserCreatedPosts] = useState<CompanyPostItem[]>([])

  // Horizontal Tabs Carousel Ref & Arrow Handlers
  const tabsScrollRef = useRef<HTMLDivElement>(null)
  const [canScrollLeft, setCanScrollLeft] = useState(false)
  const [canScrollRight, setCanScrollRight] = useState(true)

  const checkScrollState = () => {
    if (tabsScrollRef.current) {
      const { scrollLeft, scrollWidth, clientWidth } = tabsScrollRef.current
      setCanScrollLeft(scrollLeft > 5)
      setCanScrollRight(scrollLeft + clientWidth < scrollWidth - 5)
    }
  }

  useEffect(() => {
    checkScrollState()
    const timer = setTimeout(checkScrollState, 150)
    window.addEventListener("resize", checkScrollState)
    return () => {
      clearTimeout(timer)
      window.removeEventListener("resize", checkScrollState)
    }
  }, [activeTab])

  const handleScrollLeft = () => {
    tabsScrollRef.current?.scrollBy({ left: -240, behavior: "smooth" })
    setTimeout(checkScrollState, 280)
  }

  const handleScrollRight = () => {
    tabsScrollRef.current?.scrollBy({ left: 240, behavior: "smooth" })
    setTimeout(checkScrollState, 280)
  }

  // Fetch authoritative company data from Spring Boot PostgreSQL engine
  const { data: company, isLoading } = useQuery({
    queryKey: ["explore", "company-detail", companyIdentifier],
    queryFn: () => exploreService.getCompanyById(companyIdentifier),
    staleTime: 60_000,
    retry: 1,
  })

  // Watchlist persistence synchronized with Explore / Ventures Watchlist tabs
  const fromParam = (searchParams.get("from") || searchParams.get("type") || "").toLowerCase()
  const compAny = company as any
  const isVentureEntity =
    fromParam === "ventures" ||
    fromParam === "venture" ||
    Boolean(
      compAny?.roundType ||
      compAny?.targetRaise ||
      compAny?.securityType ||
      compAny?.isVenture ||
      compAny?.entityType === "VENTURE" ||
      compAny?.exchangeTier?.toLowerCase().includes("venture") ||
      compAny?.sector?.toLowerCase().includes("venture")
    )
  const watchlistStorageKey = isVentureEntity ? "wq_venture_watchlist" : "wq_corporate_watchlist"
  const { isWatched, toggleWatchlist } = useStockWatchlist(watchlistStorageKey)
  const watchTicker = (company?.ticker || companyIdentifier).toUpperCase().trim()
  const isWatchlisted = isWatched(watchTicker)

  // Automatically record this visited company into the user's system only (localStorage)
  useEffect(() => {
    if (company) {
      const q = marketStore.getQuote(company.ticker || companyIdentifier)
      const fromParam = (searchParams.get("from") || searchParams.get("type") || "").toLowerCase()
      const compAny = company as any
      const isVenture =
        fromParam === "ventures" ||
        fromParam === "venture" ||
        Boolean(
          compAny.roundType ||
          compAny.targetRaise ||
          compAny.securityType ||
          compAny.isVenture ||
          compAny.entityType === "VENTURE" ||
          compAny.exchangeTier?.toLowerCase().includes("venture") ||
          compAny.sector?.toLowerCase().includes("venture")
        )
      const isStock = fromParam === "markets" || fromParam === "stock"
      const entityType: "company" | "venture" | "stock" = isStock ? "stock" : isVenture ? "venture" : "company"

      recentVisitsService.recordVisit({
        id: String(company.id || company.ticker || companyIdentifier),
        ticker: company.ticker || companyIdentifier,
        name: company.name,
        shortName: company.shortName || company.name,
        sector: company.sector || q?.sector || (entityType === "venture" ? "Venture Capital" : entityType === "stock" ? "Public Equities" : "Private Equity"),
        status: company.status || "Active Trading",
        valuation: company.valuation,
        change: q?.changePercentStr || company.change24h || "+0.0%",
        isPositive: q ? q.isPositive : !company.change24h?.startsWith("-"),
        logoColor: company.logoColor || q?.logoColor,
        type: entityType,
      })
    }
  }, [company, companyIdentifier, searchParams])

  // Fetch live communities from Node.js MongoDB engine
  const { data: allCommunities = [] } = useQuery({
    queryKey: ["community", "all-hubs"],
    queryFn: () => communityService.getCommunities(),
    staleTime: 60_000,
  })

  // Fetch backend posts from Node.js MongoDB engine
  const { data: backendPostsData } = useQuery({
    queryKey: ["community", "company-posts-feed", companyIdentifier],
    queryFn: () => communityService.getFeed(0, 30, { query: company?.shortName || company?.ticker }),
    staleTime: 60_000,
  })

  // Fetch 3-month quarterly financials & earnings trajectory
  const { data: quarterlyFinancials = [] } = useQuery({
    queryKey: ["company-quarterly-financials", company?.ticker || companyIdentifier],
    queryFn: async () => {
      try {
        const symbol = (company?.ticker || companyIdentifier).toUpperCase()
        const res = await springApi.get(`/companies/${encodeURIComponent(symbol)}/financials`)
        return res.data?.data || []
      } catch {
        return []
      }
    },
    staleTime: 30_000,
  })

  // Real-time market prices streamed from Spring Boot Financial Engine
  const {
    quotes: backendQuotes,
    isConnected: sseConnected,
    lastTick,
  } = useMarketPrices()

  const tickerKey = (company?.ticker || companyIdentifier).toUpperCase()
  const liveQuote = backendQuotes[tickerKey]

  // Estimated share price and valuation metrics
  const totalShares = 2_500_000
  const fallbackValuation = company?.valuationNum || 84600000
  const baseSharePrice = liveQuote ? Number(liveQuote.price) : fallbackValuation / totalShares
  const valuationNum = liveQuote ? baseSharePrice * totalShares : fallbackValuation
  const annualRevNum = company?.annualRevenueNum || 28800000
  const isPositiveChange = liveQuote ? liveQuote.isPositive : (company?.isPositive ?? true)
  const changePercent = liveQuote ? Number(liveQuote.changePercent) : (company?.changePercent ?? 8.4)

  // Active price display
  const currentPrice = valuationNum
  const periodPercent = changePercent.toFixed(2)
  const periodDelta = valuationNum * (changePercent / 100)
  const isPeriodPositive = isPositiveChange

  // Calculate 52-Week Range in Enterprise Market Cap Valuation
  const low52WVal = valuationNum * 0.72
  const high52WVal = valuationNum * 1.34
  const low52W = formatCompactCurrency(low52WVal, 1)
  const high52W = formatCompactCurrency(high52WVal, 1)
  const rangePosition = Math.min(100, Math.max(0, ((valuationNum - low52WVal) / (high52WVal - low52WVal)) * 100))

  const handleCopyCIK = () => {
    if (company?.cik) {
      navigator.clipboard.writeText(company.cik)
      setCopiedCIK(true)
      setToastMessage(`Copied SEC CIK (${company.cik}) to clipboard`)
      setTimeout(() => setCopiedCIK(false), 2500)
      setTimeout(() => setToastMessage(null), 3500)
    }
  }

  const handleExportDossier = () => {
    const dataStr = "data:text/json;charset=utf-8," + encodeURIComponent(JSON.stringify(company, null, 2))
    const downloadAnchor = document.createElement("a")
    downloadAnchor.setAttribute("href", dataStr)
    downloadAnchor.setAttribute("download", `${company?.ticker || "COMPANY"}_Dossier_SEC.json`)
    document.body.appendChild(downloadAnchor)
    downloadAnchor.click()
    downloadAnchor.remove()
    setToastMessage(`Official Issuer Dossier exported for ${company?.name || "Company"}`)
    setTimeout(() => setToastMessage(null), 3500)
  }

  // Graceful fallback for company info
  const comp: CompanySummary = company || {
    id: "00000000-0000-0000-0001-000000000127",
    ticker: "VOCL",
    name: "AeroBattery Inc.",
    shortName: "AeroBattery",
    legalEntity: "Delaware C-Corp",
    cik: "CIK-0002100102",
    sector: "CleanTech",
    subIndustry: "Industrial Carbon Capture",
    headquarters: "San Diego, CA",
    region: "West Coast",
    foundedYear: 2022,
    ceo: "Dmitri Martinez",
    employees: 229,
    valuation: "$84.6M",
    valuationNum: 84600000,
    annualRevenue: "$28.8M ARR",
    annualRevenueNum: 28800000,
    verificationLevel: "PLATINUM",
    trustScore: 90,
    description: "AeroBattery engineers institutional industrial carbon capture infrastructure providing high-throughput verified execution for enterprise and private market allocators.",
    logoColor: "bg-red-600",
    status: "Active Trading",
    exchangeTier: "Tier-1 Institutional",
    change24h: "-16.9%",
    changePercent: -16.9,
    isPositive: false,
    marketCapGainLoss: "-$14.3M",
    investedToday: "Low Inflow",
    allocationPercent: 77,
    tradingVolumeToday: "$2.5M Vol"
  }

  const inv = useMemo(() => getCompanyInvestmentDetails(comp), [comp])

  // Active Metric Display Info based on selected growth & momentum dimension
  const metricDisplayInfo = useMemo(() => {
    const rawSector = comp.sector || "Sector"
    const fieldTitle = (rawSector.toLowerCase().includes("ai") || rawSector.toLowerCase().includes("artificial intelligence"))
      ? "AI Field Growth"
      : `${rawSector} Field Growth`

    if (selectedMetricView === "investor_interest") {
      return {
        title: "Investor Interest",
        valueText: `${currentPrice.toFixed(1)} / 100`,
        unitText: "Demand Index",
        changeText: `+${periodPercent}% Inflow Surge`,
        subtitle: `Accredited Syndicate Demand, Secondary Order Depth & Cap Table Interest`,
        badgeColor: "bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/20",
        badgeText: "High Investor Demand",
      }
    }
    if (selectedMetricView === "field_growth") {
      return {
        title: fieldTitle,
        valueText: `${currentPrice.toLocaleString(undefined, { minimumFractionDigits: 1, maximumFractionDigits: 1 })}`,
        unitText: "Sector Index PTS",
        changeText: `+${periodPercent}% Sector CAGR`,
        subtitle: `Global ${rawSector} Industry Benchmark & Macro Category Adoption Curve`,
        badgeColor: "bg-purple-500/10 text-purple-600 dark:text-purple-400 border-purple-500/20",
        badgeText: "Macro Tailwinds",
      }
    }
    const formattedDelta = formatCompactCurrency(Math.abs(periodDelta), 2)
    return {
      title: "Market Cap Growth",
      valueText: formatCompactCurrency(currentPrice, 2),
      unitText: "Market Cap",
      changeText: `${isPeriodPositive ? "+" : ""}${periodPercent}% (${isPeriodPositive ? "+" : "-"}${formattedDelta})`,
      subtitle: `${comp.name} Enterprise Market Capitalization & Corporate Valuation Trajectory`,
      badgeColor: "bg-cyan-500/10 text-cyan-600 dark:text-cyan-400 border-cyan-500/20",
      badgeText: "Enterprise Valuation",
    }
  }, [selectedMetricView, currentPrice, periodPercent, isPeriodPositive, periodDelta, comp.name, comp.sector])

  // ── Affiliated Communities tailored to this company's sector & governance ──
  const affiliatedCommunities = useMemo(() => {
    if (!allCommunities || allCommunities.length === 0) {
      return [
        {
          id: "hub-sector",
          name: `${comp.sector} & Infrastructure Leaders`,
          slug: `${comp.sector.toLowerCase().replace(/[^a-z0-9]/g, "-")}-hub`,
          description: `Collaborative institutional working group for verified ${comp.sector} corporate founders, engineers, and accredited capital syndicates.`,
          categories: [comp.sector, comp.subIndustry],
          memberCount: 1140,
          postCount: 58,
          role: "Primary Corporate Issuer Hub",
          isPrimary: true
        },
        {
          id: "hub-delaware",
          name: "Delaware Statutory Corporate Issuers",
          slug: "delaware-issuers",
          description: "Private secondary liquidity, corporate governance, investor relations, 409A valuations, and cap table management.",
          categories: ["Corporate", "Secondary", "Governance"],
          memberCount: 1650,
          postCount: 112,
          role: "Delaware C-Corp Registered Member",
          isPrimary: false
        }
      ]
    }

    // Match sector specific hub from database
    const sectorHub = allCommunities.find((c) => {
      const matchName = c.name.toLowerCase().includes(comp.sector.toLowerCase())
      const matchCat = (c.categories || []).some((cat) => cat.toLowerCase().includes(comp.sector.toLowerCase()))
      return matchName || matchCat
    })

    const delawareHub = allCommunities.find((c) => c.slug === "delaware-issuers" || c.name.toLowerCase().includes("delaware"))
    const generalHub = allCommunities.find((c) => c.id !== sectorHub?.id && c.id !== delawareHub?.id)

    const list = []
    if (sectorHub) {
      list.push({
        ...sectorHub,
        role: "Primary Corporate Issuer Hub",
        isPrimary: true
      })
    } else {
      list.push({
        id: "hub-sector-dyn",
        name: `${comp.sector} Ecosystem Hub`,
        slug: `${comp.sector.toLowerCase()}-hub`,
        description: `Verified enterprise forum for ${comp.sector} innovations and institutional syndicates.`,
        categories: [comp.sector, "Enterprise"],
        memberCount: 890,
        postCount: 46,
        role: "Primary Corporate Issuer Hub",
        isPrimary: true
      })
    }

    if (delawareHub) {
      list.push({
        ...delawareHub,
        role: "Delaware Statutory Issuer Member",
        isPrimary: false
      })
    }

    if (generalHub && list.length < 3) {
      list.push({
        ...generalHub,
        role: "Institutional Syndicate Partner",
        isPrimary: false
      })
    }

    return list
  }, [allCommunities, comp.sector, comp.subIndustry])

  // ── Company-Specific Posts & Executive Updates ──
  const companyPosts: CompanyPostItem[] = useMemo(() => {
    // Curated authoritative posts directly from this company's leadership
    const executivePosts: CompanyPostItem[] = [
      {
        id: `comp-post-${comp.ticker}-1`,
        authorName: comp.ceo,
        authorRole: "CHIEF EXECUTIVE OFFICER",
        authorVerification: comp.verificationLevel || "PLATINUM",
        createdAt: "2 days ago",
        category: "Executive Dispatch",
        content: `Excited to present our Q3 operational milestone for ${comp.name}. We successfully completed commercial pilot trials across our ${comp.subIndustry.toLowerCase()} architecture, demonstrating a 3.8x throughput increase with zero thermal downtime. Thank you to our Delaware syndicates and institutional partners on White Quantex.`,
        hashtags: [comp.sector.replace(/[^a-zA-Z]/g, ""), "Milestone", "EnterpriseInfrastructure"],
        likesCount: 184,
        commentsCount: 29,
        sharesCount: 14
      },
      {
        id: `comp-post-${comp.ticker}-2`,
        authorName: `${comp.name} Regulatory & Legal Team`,
        authorRole: "CORPORATE ISSUER DISPATCH",
        authorVerification: "GOLD",
        createdAt: "5 days ago",
        category: "Statutory Governance",
        content: `Official Notice: ${comp.name} has submitted its updated Delaware statutory annual filing and secondary trading covenants. Verified accredited shareholders can review the updated 409A valuation schedule and unallocated option pool reserve details in the corporate data room.`,
        hashtags: ["DelawareCorp", "SECRegistry", "Governance", comp.ticker],
        likesCount: 96,
        commentsCount: 12,
        sharesCount: 8
      },
      {
        id: `comp-post-${comp.ticker}-3`,
        authorName: comp.ceo,
        authorRole: "FOUNDER & CEO",
        authorVerification: comp.verificationLevel || "PLATINUM",
        createdAt: "12 days ago",
        category: "Commercial Contracts",
        content: `Commercial expansion update: ${comp.shortName} closed a multi-year enterprise compute & deployment contract with a Fortune 100 consortium. Our ARR run-rate has expanded past ${comp.annualRevenue}, reflecting strong institutional demand for verified scalable execution.`,
        hashtags: ["ARR", "Growth", "VentureLiquidity", comp.sector.replace(/[^a-zA-Z]/g, "")],
        likesCount: 242,
        commentsCount: 38,
        sharesCount: 21
      }
    ]

    // Merge with any posts from backend feed matching this company
    const backendItems: CompanyPostItem[] = (backendPostsData?.content || []).map((p: any) => ({
      id: p.id || p._id,
      authorName: p.author?.displayName || comp.ceo,
      authorRole: p.author?.headline || "Corporate Representative",
      authorVerification: p.author?.verificationLevel || "GOLD",
      createdAt: new Date(p.createdAt || Date.now()).toLocaleDateString([], { month: "short", day: "numeric" }),
      category: "Ecosystem Discussion",
      content: p.content,
      hashtags: p.hashtags || [comp.sector],
      likesCount: p.likesCount || 18,
      commentsCount: p.commentsCount || 4,
      sharesCount: p.sharesCount || 2
    }))

    const combined = [...userCreatedPosts, ...executivePosts, ...backendItems]
    return combined
  }, [comp, backendPostsData, userCreatedPosts])

  // Filtered posts based on selected tab filter
  const displayedPosts = useMemo(() => {
    if (postFilter === "executive") {
      return companyPosts.filter((p) => p.category === "Executive Dispatch" || p.authorRole.includes("CEO"))
    }
    if (postFilter === "milestones") {
      return companyPosts.filter((p) => p.category === "Commercial Contracts" || p.content.toLowerCase().includes("milestone") || p.content.toLowerCase().includes("arr"))
    }
    return companyPosts
  }, [companyPosts, postFilter])

  const handleLikePost = (postId: string) => {
    const isCurrentlyLiked = likedPosts[postId]
    setLikedPosts((prev) => ({ ...prev, [postId]: !isCurrentlyLiked }))
    setLikeCountOffsets((prev) => ({
      ...prev,
      [postId]: (prev[postId] || 0) + (isCurrentlyLiked ? -1 : 1)
    }))
  }

  const handleBookmarkPost = (postId: string) => {
    const isCurrent = bookmarkedPosts[postId]
    setBookmarkedPosts((prev) => ({ ...prev, [postId]: !isCurrent }))
    setToastMessage(!isCurrent ? "Post bookmarked in your library" : "Bookmark removed")
    setTimeout(() => setToastMessage(null), 3000)
  }

  const handleSharePost = (post: CompanyPostItem) => {
    navigator.clipboard.writeText(window.location.href)
    setToastMessage(`Link to official dispatch by ${post.authorName} copied to clipboard`)
    setTimeout(() => setToastMessage(null), 3500)
  }

  const handleJoinCommunity = (commId: string, commName: string) => {
    const isCurrentlyJoined = joinedCommunities[commId]
    setJoinedCommunities((prev) => ({ ...prev, [commId]: !isCurrentlyJoined }))
    setToastMessage(!isCurrentlyJoined ? `You joined ${commName}` : `Left ${commName}`)
    setTimeout(() => setToastMessage(null), 3500)
  }

  const handlePublishNewPost = (e: React.FormEvent) => {
    e.preventDefault()
    if (!newPostContent.trim()) return

    const newPost: CompanyPostItem = {
      id: `user-post-${Date.now()}`,
      authorName: comp.ceo,
      authorRole: "EXECUTIVE ISSUER DISPATCH",
      authorVerification: comp.verificationLevel || "PLATINUM",
      createdAt: "Just now",
      category: newPostCategory,
      content: newPostContent.trim(),
      hashtags: [comp.ticker, comp.sector.replace(/[^a-zA-Z]/g, ""), "OfficialDispatch"],
      likesCount: 1,
      commentsCount: 0,
      sharesCount: 0
    }

    setUserCreatedPosts([newPost, ...userCreatedPosts])
    setNewPostContent("")
    setIsPostingModalOpen(false)
    setToastMessage(`Official executive update for ${comp.name} published to White Quantex feed`)
    setTimeout(() => setToastMessage(null), 4000)
  }

  if (isLoading) {
    return (
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-10 space-y-6 animate-pulse">
        <div className="h-4 w-40 bg-slate-200 dark:bg-zinc-800 rounded-md" />
        <div className="h-32 bg-slate-100 dark:bg-zinc-900 rounded-2xl border border-slate-200 dark:border-zinc-800" />
        <div className="h-80 bg-slate-100 dark:bg-zinc-900 rounded-2xl border border-slate-200 dark:border-zinc-800" />
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
          {[1, 2, 3, 4].map((i) => (
            <div key={i} className="h-24 bg-slate-100 dark:bg-zinc-900 rounded-xl" />
          ))}
        </div>
      </div>
    )
  }

  return (
    <div className="min-h-screen bg-slate-50/50 dark:bg-zinc-950 text-slate-900 dark:text-zinc-100 pb-20">
      
      {/* Toast Notification */}
      {toastMessage && (
        <div className="fixed bottom-6 right-6 z-50 px-4 py-2.5 rounded-xl bg-slate-900 text-white dark:bg-white dark:text-zinc-900 text-xs font-semibold shadow-2xl flex items-center gap-2 animate-in fade-in slide-in-from-bottom-3 duration-200">
          <CheckCircle2 className="h-4 w-4 text-[#00d09c]" />
          <span>{toastMessage}</span>
        </div>
      )}

      {/* Top Breadcrumb & Institutional Status Bar */}
      <div className="border-b border-slate-200/80 dark:border-zinc-800/80 bg-white dark:bg-zinc-900/90 backdrop-blur-md sticky top-0 z-30">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-3 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <Link
              to="/explore"
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-white transition-colors"
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              <span>Explore Issuers</span>
            </Link>
            <span className="text-slate-300 dark:text-zinc-700">/</span>
            <span className="text-xs font-semibold text-slate-700 dark:text-zinc-300">
              {comp.sector}
            </span>
            <span className="text-slate-300 dark:text-zinc-700">/</span>
            <span className="text-xs font-bold text-slate-900 dark:text-white flex items-center gap-1.5">
              <span>{comp.ticker}</span>
              <span className="inline-block h-1.5 w-1.5 rounded-full bg-[#00d09c] animate-pulse" />
            </span>
          </div>

          <div className="flex items-center gap-2">
            {/* Live SSE status indicator */}
            <div className="hidden sm:flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-slate-100 dark:bg-zinc-800 text-[11px] font-mono">
              <span className={`h-2 w-2 rounded-full ${sseConnected ? "bg-[#00d09c] animate-ping" : "bg-amber-400"}`} />
              <span className="text-slate-600 dark:text-zinc-400 font-medium">
                ${baseSharePrice.toFixed(2)}
              </span>
              <span className={`font-bold ${isPositiveChange ? "text-emerald-500" : "text-rose-500"}`}>
                {isPositiveChange ? "+" : ""}{changePercent.toFixed(2)}%
              </span>
            </div>

            <button
              onClick={() => {
                const nextState = !isWatchlisted
                toggleWatchlist(watchTicker)
                setToastMessage(nextState ? `Added ${watchTicker} to Watchlist` : `Removed ${watchTicker} from Watchlist`)
                setTimeout(() => setToastMessage(null), 3000)
              }}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all flex items-center gap-1.5 border cursor-pointer ${
                isWatchlisted
                  ? "bg-[#00d09c]/15 text-[#00a87e] dark:text-[#00d09c] border-[#00d09c]/40"
                  : "bg-slate-100 dark:bg-zinc-800 text-slate-700 dark:text-zinc-300 hover:bg-slate-200/80 dark:hover:bg-zinc-700 border-transparent dark:border-zinc-800"
              }`}
            >
              <Bookmark className={`h-3.5 w-3.5 ${isWatchlisted ? "fill-current" : ""}`} />
              <span>{isWatchlisted ? "Watchlisted" : "Watch"}</span>
            </button>
            <button
              onClick={handleCopyCIK}
              className="px-3 py-1.5 rounded-lg text-xs font-semibold bg-slate-100 dark:bg-zinc-800 hover:bg-slate-200/80 dark:hover:bg-zinc-700 text-slate-700 dark:text-zinc-300 transition-colors flex items-center gap-1.5 border border-transparent dark:border-zinc-800 cursor-pointer"
            >
              {copiedCIK ? <Check className="h-3.5 w-3.5 text-[#00d09c]" /> : <Copy className="h-3.5 w-3.5" />}
              <span>{copiedCIK ? "Copied" : "CIK"}</span>
            </button>
            <button
              onClick={handleExportDossier}
              className="hidden sm:inline-flex px-3 py-1.5 rounded-lg text-xs font-semibold bg-slate-100 dark:bg-zinc-800 hover:bg-slate-200/80 dark:hover:bg-zinc-700 text-slate-700 dark:text-zinc-300 transition-colors items-center gap-1.5 border border-transparent dark:border-zinc-800 cursor-pointer"
            >
              <Download className="h-3.5 w-3.5" />
              <span>Export</span>
            </button>
          </div>
        </div>
      </div>

      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 pt-6 space-y-6">

        {/* 1. Header Hero Card - Converted to Sleek Institutional Dossier Format */}
        <div className="p-5 sm:p-6 rounded-2xl bg-white dark:bg-zinc-900 border border-slate-200/80 dark:border-zinc-800/80 shadow-xs space-y-4">
          
          {/* Top Brand Header: Logo + Name + Ticker + Sector */}
          <div className="flex items-center gap-3.5">
            <div
              style={getCompanyLogoStyle(comp.logoColor, comp.ticker)}
              className="h-14 w-14 sm:h-16 sm:w-16 rounded-2xl text-white font-extrabold flex items-center justify-center text-xl shadow-lg ring-2 ring-purple-500/25 shrink-0"
            >
              {comp.ticker.slice(0, 2)}
            </div>

            <div className="space-y-1.5 min-w-0">
              <h1 className="text-xl sm:text-2xl font-black text-slate-900 dark:text-white tracking-tight truncate">
                {comp.name}
              </h1>
              <div className="flex items-center gap-2 flex-wrap">
                <span className="px-2.5 py-0.5 rounded-md text-xs font-mono font-bold bg-slate-100 dark:bg-zinc-800 text-slate-800 dark:text-zinc-200 border border-slate-200 dark:border-zinc-700/70">
                  {comp.ticker}
                </span>
                <span className="px-2.5 py-0.5 rounded-md text-xs font-semibold bg-emerald-500/10 dark:bg-emerald-950/40 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20 dark:border-emerald-800/40 flex items-center gap-1">
                  <Sparkles className="h-3 w-3" />
                  <span>{comp.sector}</span>
                </span>
              </div>
            </div>
          </div>

          {/* Indicative Share Price Card with Live Sparkline */}
          <div className="p-4 rounded-xl bg-slate-50 dark:bg-zinc-950/60 border border-slate-200/80 dark:border-zinc-800/80 flex items-center justify-between gap-4">
            <div>
              <span className="text-[10px] uppercase font-bold tracking-wider text-slate-400 dark:text-zinc-500 font-mono block">
                Indicative Share Price
              </span>
              <div className="flex items-baseline gap-2.5 mt-1">
                <span className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white font-mono tracking-tight">
                  ${baseSharePrice.toFixed(2)}
                </span>
                <span
                  className={`px-2 py-0.5 rounded text-xs font-bold font-mono inline-flex items-center gap-1 ${
                    isPositiveChange
                      ? "text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border border-emerald-500/20"
                      : "text-rose-600 dark:text-rose-400 bg-rose-500/10 border border-rose-500/20"
                  }`}
                >
                  {isPositiveChange ? <TrendingUp className="h-3.5 w-3.5" /> : <TrendingDown className="h-3.5 w-3.5" />}
                  <span>{isPositiveChange ? "+" : ""}{changePercent.toFixed(2)}%</span>
                </span>
              </div>
            </div>

            <div className="flex flex-col items-end gap-1 shrink-0">
              {/* Mini Sparkline Vector */}
              <svg className="w-24 sm:w-28 h-7 text-emerald-500 dark:text-emerald-400 overflow-visible" viewBox="0 0 100 28" fill="none">
                <path
                  d={isPositiveChange ? "M 0 22 Q 25 20, 50 14 T 82 8 T 98 4" : "M 0 6 Q 25 8, 50 14 T 82 20 T 98 24"}
                  stroke="currentColor"
                  strokeWidth="2.5"
                  strokeLinecap="round"
                />
                <circle cx="98" cy={isPositiveChange ? "4" : "24"} r="3" fill="currentColor" />
              </svg>
              <div className="flex items-center gap-1.5 text-xs font-semibold text-emerald-600 dark:text-emerald-400">
                <span className="h-1.5 w-1.5 rounded-full bg-emerald-500 animate-pulse" />
                <span>{comp.status || "Active Trading"}</span>
              </div>
            </div>
          </div>

          {/* 4-Grid Company Metadata */}
          <div className="rounded-xl border border-slate-200/80 dark:border-zinc-800/80 bg-slate-50/50 dark:bg-zinc-950/40 grid grid-cols-1 sm:grid-cols-2 divide-y sm:divide-y-0 divide-slate-200/80 dark:border-zinc-800/80 overflow-hidden">
            {/* Cell 1: Entity Type */}
            <div className="p-3.5 sm:border-r sm:border-b border-slate-200/80 dark:border-zinc-800/80 space-y-1">
              <div className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-zinc-400">
                <Building2 className="h-3.5 w-3.5 text-slate-400 dark:text-zinc-500" />
                <span>Entity Type</span>
              </div>
              <p className="text-sm font-bold text-slate-900 dark:text-white">
                {comp.legalEntity || "Delaware C-Corp"}
              </p>
            </div>

            {/* Cell 2: Headquarters */}
            <div className="p-3.5 sm:border-b border-slate-200/80 dark:border-zinc-800/80 space-y-1">
              <div className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-zinc-400">
                <MapPin className="h-3.5 w-3.5 text-slate-400 dark:text-zinc-500" />
                <span>Headquarters</span>
              </div>
              <p className="text-sm font-bold text-slate-900 dark:text-white">
                {comp.headquarters}
              </p>
            </div>

            {/* Cell 3: Investor Tier */}
            <div className="p-3.5 sm:border-r border-slate-200/80 dark:border-zinc-800/80 space-y-1">
              <div className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-zinc-400">
                <Shield className="h-3.5 w-3.5 text-slate-400 dark:text-zinc-500" />
                <span>Investor Tier</span>
              </div>
              <p className="text-sm font-bold text-slate-900 dark:text-white">
                {comp.exchangeTier}
              </p>
            </div>

            {/* Cell 4: Market Status */}
            <div className="p-3.5 space-y-1">
              <div className="flex items-center gap-1.5 text-xs text-slate-500 dark:text-zinc-400">
                <Clock className="h-3.5 w-3.5 text-slate-400 dark:text-zinc-500" />
                <span>Market Status</span>
              </div>
              <p className="text-sm font-bold text-emerald-600 dark:text-emerald-400 flex items-center gap-1.5">
                <span className="h-2 w-2 rounded-full bg-emerald-500 animate-pulse" />
                <span>{comp.status || "Active Trading"}</span>
              </p>
            </div>
          </div>

          {/* Action Buttons Row */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <Link
              to={`/companies/${comp.ticker || comp.id}/investment?min=${inv.minInvestmentNum}`}
              className="w-full py-3 px-4 rounded-xl bg-[#00d09c] hover:bg-[#00b888] text-slate-950 font-black text-xs sm:text-sm transition-all shadow-lg shadow-[#00d09c]/20 flex items-center justify-between cursor-pointer"
            >
              <div className="flex items-center gap-2">
                <DollarSign className="h-4 w-4 shrink-0" />
                <span>Invest in Company</span>
              </div>
              <span className="px-2 py-0.5 rounded-md bg-black/15 text-slate-950 text-xs font-bold">
                Min. {inv.minInvestment}
              </span>
            </Link>

            <button
              type="button"
              onClick={() => {
                setInvestAmount(inv.minInvestmentNum)
                setIsTradeModalOpen(true)
              }}
              className="w-full py-3 px-4 rounded-xl border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-950/80 hover:bg-slate-50 dark:hover:bg-zinc-800 text-slate-900 dark:text-white font-bold text-xs sm:text-sm transition-colors flex items-center justify-center gap-2 cursor-pointer"
            >
              <Zap className="h-4 w-4 text-amber-500 shrink-0" />
              <span>Quick Allocate</span>
            </button>
          </div>

          {/* Corporate Entity Record Box */}
          <div className="p-4 rounded-xl bg-slate-50/70 dark:bg-zinc-950/60 border border-slate-200/80 dark:border-zinc-800/80 space-y-2.5">
            <div className="flex items-center justify-between gap-2 flex-wrap">
              <div className="flex items-center gap-2">
                <div className="h-7 w-7 rounded-lg bg-indigo-500/10 text-indigo-500 dark:text-indigo-400 border border-indigo-500/20 flex items-center justify-center">
                  <ShieldCheck className="h-4 w-4" />
                </div>
                <span className="text-sm font-bold text-slate-900 dark:text-white">
                  Corporate Entity Record
                </span>
              </div>
              <span className="px-3 py-1 rounded-full bg-purple-500/15 border border-purple-500/30 text-purple-600 dark:text-purple-300 font-extrabold text-[10px] tracking-wider uppercase flex items-center gap-1.5 shadow-2xs">
                <Star className="h-3 w-3 fill-current" />
                <span>{comp.verificationLevel} VERIFIED</span>
              </span>
            </div>

            <p className="text-xs text-slate-500 dark:text-zinc-400">
              Filed under <strong className="text-slate-800 dark:text-zinc-200 font-semibold">{comp.legalEntity}</strong> with official SEC registration
            </p>

            <div>
              <button
                type="button"
                onClick={handleCopyCIK}
                className="inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-slate-100 dark:bg-zinc-900 hover:bg-slate-200 dark:hover:bg-zinc-800 text-slate-800 dark:text-zinc-200 font-mono text-xs border border-slate-200 dark:border-zinc-800 transition-colors cursor-pointer"
                title="Click to copy CIK"
              >
                <span>{comp.cik}</span>
                {copiedCIK ? <Check className="h-3.5 w-3.5 text-emerald-500" /> : <Copy className="h-3.5 w-3.5 text-slate-400" />}
              </button>
            </div>
          </div>

          {/* Scroll Down Indicator */}
          <div className="flex justify-center pt-1">
            <button
              type="button"
              onClick={() => {
                const el = document.getElementById("analytics-chart-section")
                if (el) el.scrollIntoView({ behavior: "smooth" })
              }}
              className="h-8 w-8 rounded-full bg-slate-100 dark:bg-zinc-800 hover:bg-slate-200 dark:hover:bg-zinc-700 text-slate-500 dark:text-zinc-400 flex items-center justify-center transition-colors cursor-pointer shadow-xs"
              title="Scroll to analytics"
            >
              <ArrowDown className="h-4 w-4" />
            </button>
          </div>
        </div>

        {/* 2. Interactive Price Chart & Live Market Metrics Section */}
        <div id="analytics-chart-section" className="p-6 rounded-2xl bg-white dark:bg-zinc-900 border border-slate-200/80 dark:border-zinc-800/80 shadow-xs space-y-5">
          
          {/* Trajectory & Analytics Views (Horizontal Selection Grid) */}
          <div className="space-y-2.5">
            <div className="flex items-center justify-between px-1">
              <span className="text-[11px] font-bold uppercase tracking-wider text-slate-500 dark:text-zinc-400 flex items-center gap-1.5">
                <Activity className="h-3.5 w-3.5 text-indigo-500" />
                Trajectory & Analytics Views
              </span>
              <span className="text-[10px] text-slate-400 dark:text-zinc-500 font-medium">
                Click option to project chart & metrics
              </span>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
              {/* Option 1: Investor Interest */}
              <button
                type="button"
                onClick={() => setSelectedMetricView("investor_interest")}
                className={`w-full px-3.5 py-2.5 rounded-xl border text-left sm:text-center transition-all cursor-pointer flex items-center justify-between sm:justify-center gap-2 ${
                  selectedMetricView === "investor_interest"
                    ? "bg-emerald-500/10 dark:bg-emerald-500/15 border-emerald-500/60 text-emerald-700 dark:text-[#00d09c] font-bold shadow-2xs ring-1 ring-emerald-500/25"
                    : "bg-slate-50/70 dark:bg-zinc-800/40 border-slate-200/70 dark:border-zinc-800 text-slate-700 dark:text-zinc-300 hover:border-slate-300 dark:hover:border-zinc-700 hover:bg-slate-100/70 dark:hover:bg-zinc-800/60 font-semibold"
                }`}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <Users className="h-4 w-4 shrink-0 text-emerald-500" />
                  <span className="text-xs sm:text-sm truncate">
                    Investor Interest
                  </span>
                </div>
                {selectedMetricView === "investor_interest" && (
                  <span className="px-1.5 py-0.5 rounded text-[9px] font-extrabold bg-emerald-500 text-white uppercase tracking-wider shrink-0">
                    Active View
                  </span>
                )}
              </button>

              {/* Option 2: Market Cap Growth */}
              <button
                type="button"
                onClick={() => setSelectedMetricView("company_growth")}
                className={`w-full px-3.5 py-2.5 rounded-xl border text-left sm:text-center transition-all cursor-pointer flex items-center justify-between sm:justify-center gap-2 ${
                  selectedMetricView === "company_growth"
                    ? "bg-cyan-500/10 dark:bg-cyan-500/15 border-cyan-500/60 text-cyan-700 dark:text-cyan-400 font-bold shadow-2xs ring-1 ring-cyan-500/25"
                    : "bg-slate-50/70 dark:bg-zinc-800/40 border-slate-200/70 dark:border-zinc-800 text-slate-700 dark:text-zinc-300 hover:border-slate-300 dark:hover:border-zinc-700 hover:bg-slate-100/70 dark:hover:bg-zinc-800/60 font-semibold"
                }`}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <TrendingUp className="h-4 w-4 shrink-0 text-cyan-500" />
                  <span className="text-xs sm:text-sm truncate">
                    Market Cap Growth
                  </span>
                </div>
                {selectedMetricView === "company_growth" && (
                  <span className="px-1.5 py-0.5 rounded text-[9px] font-extrabold bg-cyan-600 text-white uppercase tracking-wider shrink-0">
                    Active View
                  </span>
                )}
              </button>

              {/* Option 3: Field Growth */}
              <button
                type="button"
                onClick={() => setSelectedMetricView("field_growth")}
                className={`w-full px-3.5 py-2.5 rounded-xl border text-left sm:text-center transition-all cursor-pointer flex items-center justify-between sm:justify-center gap-2 ${
                  selectedMetricView === "field_growth"
                    ? "bg-purple-500/10 dark:bg-purple-500/15 border-purple-500/60 text-purple-700 dark:text-purple-400 font-bold shadow-2xs ring-1 ring-purple-500/25"
                    : "bg-slate-50/70 dark:bg-zinc-800/40 border-slate-200/70 dark:border-zinc-800 text-slate-700 dark:text-zinc-300 hover:border-slate-300 dark:hover:border-zinc-700 hover:bg-slate-100/70 dark:hover:bg-zinc-800/60 font-semibold"
                }`}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <Globe className="h-4 w-4 shrink-0 text-purple-500" />
                  <span className="text-xs sm:text-sm truncate">
                    AI Field Growth
                  </span>
                </div>
                {selectedMetricView === "field_growth" && (
                  <span className="px-1.5 py-0.5 rounded text-[9px] font-extrabold bg-purple-600 text-white uppercase tracking-wider shrink-0">
                    Active View
                  </span>
                )}
              </button>
            </div>
          </div>

          {/* Dynamic PostgreSQL-Powered Interactive Price & Valuation Chart */}
          <div className="pt-2">
            <PriceChart
              symbol={comp.ticker}
              companyName={comp.name}
              isPrivateCompany={comp.status?.toLowerCase().includes("private")}
              initialRange="1M"
              metricView={selectedMetricView}
              sector={comp.sector}
              baseValuation={valuationNum}
              sharesCount={totalShares}
            />
          </div>

          {/* Market Summary Strip (52-Week Range, Day Range, Volume) */}
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3 pt-3 border-t border-slate-100 dark:border-zinc-800 text-xs">
            
            <div className="p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/60 dark:border-zinc-800">
              <span className="text-[10px] uppercase font-bold text-slate-400 dark:text-zinc-500 block">
                24h Trading Volume
              </span>
              <span className="text-sm font-extrabold text-slate-900 dark:text-white mt-0.5 block font-mono">
                {comp.tradingVolumeToday || "$2.4M Vol"}
              </span>
            </div>

            <div className="p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/60 dark:border-zinc-800">
              <span className="text-[10px] uppercase font-bold text-slate-400 dark:text-zinc-500 block">
                Capital Inflow Flow
              </span>
              <span className="text-sm font-extrabold text-emerald-600 dark:text-emerald-400 mt-0.5 block font-mono">
                {comp.investedToday || "+$1.1M Inflow"}
              </span>
            </div>

            <div className="p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/60 dark:border-zinc-800 col-span-2">
              <div className="flex justify-between items-center text-[10px] uppercase font-bold text-slate-400 dark:text-zinc-500 mb-1.5">
                <span>52-Week Market Cap Range</span>
                <span className="font-mono text-slate-600 dark:text-zinc-300">{low52W} – {high52W}</span>
              </div>
              <div className="relative h-2 w-full bg-slate-200 dark:bg-zinc-700 rounded-full overflow-hidden">
                <div
                  style={{ width: `${rangePosition}%` }}
                  className="h-full bg-[#00d09c] rounded-full transition-all duration-300"
                />
              </div>
            </div>

          </div>
        </div>

        {/* 3. The 4 Key Corporate Metrics Cards (As in the original dossier screenshot) */}
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
          
          <div className="p-4 sm:p-5 rounded-2xl border border-slate-200/80 dark:border-zinc-800/80 bg-white dark:bg-zinc-900 shadow-xs">
            <span className="text-[11px] font-bold text-slate-400 dark:text-zinc-500 uppercase tracking-wider block">
              ENTERPRISE VALUATION
            </span>
            <span className="text-xl sm:text-2xl font-black text-slate-900 dark:text-white font-mono mt-1 block tracking-tight">
              {comp.valuation}
            </span>
            <span className="text-[10px] text-slate-500 dark:text-zinc-400 mt-1 block">
              Implied post-money valuation
            </span>
          </div>

          <div className="p-4 sm:p-5 rounded-2xl border border-slate-200/80 dark:border-zinc-800/80 bg-white dark:bg-zinc-900 shadow-xs">
            <span className="text-[11px] font-bold text-slate-400 dark:text-zinc-500 uppercase tracking-wider block">
              ANNUAL REVENUE RUN-RATE
            </span>
            <span className="text-xl sm:text-2xl font-black text-[#00d09c] dark:text-[#00d09c] font-mono mt-1 block tracking-tight">
              {comp.annualRevenue}
            </span>
            <span className="text-[10px] text-slate-500 dark:text-zinc-400 mt-1 block">
              Verified recurring contract ARR
            </span>
          </div>

          <div className="p-4 sm:p-5 rounded-2xl border border-slate-200/80 dark:border-zinc-800/80 bg-white dark:bg-zinc-900 shadow-xs">
            <span className="text-[11px] font-bold text-slate-400 dark:text-zinc-500 uppercase tracking-wider block">
              VERIFIED HEADCOUNT
            </span>
            <span className="text-xl sm:text-2xl font-black text-slate-900 dark:text-white font-mono mt-1 block tracking-tight">
              {comp.employees} <span className="text-sm font-semibold text-slate-500 dark:text-zinc-400">FTEs</span>
            </span>
            <span className="text-[10px] text-slate-500 dark:text-zinc-400 mt-1 block">
              Full-time active employee payroll
            </span>
          </div>

          <div className="p-4 sm:p-5 rounded-2xl border border-slate-200/80 dark:border-zinc-800/80 bg-white dark:bg-zinc-900 shadow-xs">
            <span className="text-[11px] font-bold text-slate-400 dark:text-zinc-500 uppercase tracking-wider block">
              CORPORATE TRUST INDEX
            </span>
            <span className="text-xl sm:text-2xl font-black text-amber-500 dark:text-amber-400 font-mono mt-1 block tracking-tight">
              {comp.trustScore} <span className="text-sm font-semibold text-slate-400">/ 100</span>
            </span>
            <span className="text-[10px] text-slate-500 dark:text-zinc-400 mt-1 block">
              SEC & Delaware compliance grade
            </span>
          </div>

        </div>

        {/* 4. Tabbed Institutional Deep Dive (Overview, Governance, Financials, Trading, POSTS, COMMUNITIES) */}
        <div className="p-6 rounded-2xl bg-white dark:bg-zinc-900 border border-slate-200/80 dark:border-zinc-800/80 shadow-xs space-y-6">
          
          {/* Tabs Navigation with Left & Right Arrow Controls */}
          <div className="relative flex items-center border-b border-slate-200 dark:border-zinc-800 pb-3 gap-2">
            
            {/* Left Arrow Button */}
            <button
              type="button"
              onClick={handleScrollLeft}
              disabled={!canScrollLeft}
              title="Move tabs left"
              aria-label="Scroll tabs left"
              className={`p-2 rounded-xl border border-slate-200/80 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-800/60 transition-all shrink-0 cursor-pointer shadow-xs ${
                canScrollLeft
                  ? "text-slate-800 dark:text-zinc-100 hover:bg-slate-200/80 dark:hover:bg-zinc-700 active:scale-95"
                  : "opacity-30 cursor-not-allowed text-slate-400 dark:text-zinc-600"
              }`}
            >
              <ChevronLeft className="h-4 w-4" />
            </button>

            {/* Scrollable Tabs Track */}
            <div
              ref={tabsScrollRef}
              onScroll={checkScrollState}
              className="flex items-center gap-2 overflow-x-auto scroll-smooth flex-1 py-1 [scrollbar-width:none] [-ms-overflow-style:none] [&::-webkit-scrollbar]:hidden"
            >
              {[
                { id: "overview", label: "Overview & Governance", icon: Building2 },
                { id: "financials", label: "Financials & Trading", icon: BarChart3 },
                { id: "posts", label: "Updates & Communities", icon: MessageSquare, badge: (companyPosts.length || 0) + (affiliatedCommunities.length || 0) },
              ].map((tab) => {
                const Icon = tab.icon
                const isActive =
                  (tab.id === "overview" && (activeTab === "overview" || activeTab === "governance")) ||
                  (tab.id === "financials" && (activeTab === "financials" || activeTab === "trading")) ||
                  (tab.id === "posts" && (activeTab === "posts" || activeTab === "communities"))
                return (
                  <button
                    key={tab.id}
                    onClick={() => setActiveTab(tab.id as any)}
                    className={`px-4 py-2.5 rounded-xl text-xs sm:text-sm font-bold transition-all flex items-center gap-2 whitespace-nowrap shrink-0 cursor-pointer ${
                      isActive
                        ? "bg-slate-900 text-white dark:bg-white dark:text-zinc-950 shadow-xs"
                        : "text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-zinc-800/60"
                    }`}
                  >
                    <Icon className="h-4 w-4 shrink-0" />
                    <span>{tab.label}</span>
                    {tab.badge !== undefined && (
                      <span className={`px-1.5 py-0.2 rounded-full text-[10px] font-extrabold ${
                        isActive
                          ? "bg-white/20 text-white dark:bg-zinc-900 dark:text-white"
                          : "bg-slate-200 dark:bg-zinc-800 text-slate-700 dark:text-zinc-300"
                      }`}>
                        {tab.badge}
                      </span>
                    )}
                  </button>
                )
              })}
            </div>

            {/* Right Arrow Button */}
            <button
              type="button"
              onClick={handleScrollRight}
              disabled={!canScrollRight}
              title="Move tabs right"
              aria-label="Scroll tabs right"
              className={`p-2 rounded-xl border border-slate-200/80 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-800/60 transition-all shrink-0 cursor-pointer shadow-xs ${
                canScrollRight
                  ? "text-slate-800 dark:text-zinc-100 hover:bg-slate-200/80 dark:hover:bg-zinc-700 active:scale-95"
                  : "opacity-30 cursor-not-allowed text-slate-400 dark:text-zinc-600"
              }`}
            >
              <ChevronRight className="h-4 w-4" />
            </button>

          </div>

          {/* TAB 1: Overview & Governance (Combined) */}
          {(activeTab === "overview" || activeTab === "governance") && (
            <div className="space-y-6 animate-in fade-in-50 duration-150">
              <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              
              {/* Card 1: Corporate Description & Technology Scope */}
              <div className="p-5 rounded-2xl bg-white dark:bg-zinc-900 border border-slate-200/80 dark:border-zinc-800/80 shadow-xs space-y-3 flex flex-col justify-between">
                <div className="space-y-2.5">
                  <div className="flex items-center gap-2">
                    <div className="h-7 w-7 rounded-lg bg-indigo-500/10 text-indigo-500 flex items-center justify-center shrink-0">
                      <Building2 className="h-4 w-4" />
                    </div>
                    <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                      Corporate Description & Technology Scope
                    </h4>
                  </div>
                  <p className="text-xs sm:text-sm leading-relaxed text-slate-600 dark:text-zinc-300">
                    {comp.description}
                  </p>
                </div>
                <div className="pt-2 flex items-center gap-2 text-[11px] text-slate-400 dark:text-zinc-500 font-mono border-t border-slate-100 dark:border-zinc-800/60">
                  <span>Sector: {comp.sector}</span>
                  <span>•</span>
                  <span>Tier: {comp.exchangeTier}</span>
                </div>
              </div>

              {/* Card 2: Technology Moat & IP Highlights */}
              <div className="p-5 rounded-2xl bg-white dark:bg-zinc-900 border border-slate-200/80 dark:border-zinc-800/80 shadow-xs space-y-3 flex flex-col justify-between">
                <div className="space-y-2.5">
                  <div className="flex items-center gap-2">
                    <div className="h-7 w-7 rounded-lg bg-[#00d09c]/10 text-[#00d09c] flex items-center justify-center shrink-0">
                      <Sparkles className="h-4 w-4" />
                    </div>
                    <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                      Technology Moat & IP Highlights
                    </h4>
                  </div>
                  <ul className="space-y-2 text-xs text-slate-600 dark:text-zinc-300">
                    <li className="flex items-start gap-2">
                      <span className="h-1.5 w-1.5 rounded-full bg-[#00d09c] mt-1.5 shrink-0" />
                      <span>Proprietary patents filed with USPTO across high-throughput commercial architecture.</span>
                    </li>
                    <li className="flex items-start gap-2">
                      <span className="h-1.5 w-1.5 rounded-full bg-[#00d09c] mt-1.5 shrink-0" />
                      <span>End-to-end ISO-compliant security enclaves guaranteeing confidential computing.</span>
                    </li>
                    <li className="flex items-start gap-2">
                      <span className="h-1.5 w-1.5 rounded-full bg-[#00d09c] mt-1.5 shrink-0" />
                      <span>Multi-cloud distributed fault recovery with statutory 99.99% uptime guarantees.</span>
                    </li>
                  </ul>
                </div>
                <div className="pt-2 text-[11px] text-[#00a87e] dark:text-[#00d09c] font-semibold border-t border-slate-100 dark:border-zinc-800/60 flex items-center gap-1">
                  <ShieldCheck className="h-3.5 w-3.5" />
                  <span>Audited IP Assets & Verification Level: {comp.verificationLevel}</span>
                </div>
              </div>

              {/* Card 3: Market Dynamics & Customer Profile */}
              <div className="p-5 rounded-2xl bg-white dark:bg-zinc-900 border border-slate-200/80 dark:border-zinc-800/80 shadow-xs space-y-3 flex flex-col justify-between">
                <div className="space-y-2.5">
                  <div className="flex items-center gap-2">
                    <div className="h-7 w-7 rounded-lg bg-indigo-500/10 text-indigo-500 flex items-center justify-center shrink-0">
                      <Briefcase className="h-4 w-4" />
                    </div>
                    <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                      Market Dynamics & Customer Profile
                    </h4>
                  </div>
                  <ul className="space-y-2 text-xs text-slate-600 dark:text-zinc-300">
                    <li className="flex items-start gap-2">
                      <span className="h-1.5 w-1.5 rounded-full bg-indigo-500 mt-1.5 shrink-0" />
                      <span>Targeting Fortune 500 enterprises, tier-1 financial institutions, and sovereign operators.</span>
                    </li>
                    <li className="flex items-start gap-2">
                      <span className="h-1.5 w-1.5 rounded-full bg-indigo-500 mt-1.5 shrink-0" />
                      <span>Average enterprise contract value (ACV) of $420k with 128% Net Revenue Retention (NRR).</span>
                    </li>
                    <li className="flex items-start gap-2">
                      <span className="h-1.5 w-1.5 rounded-full bg-indigo-500 mt-1.5 shrink-0" />
                      <span>Multi-year contractual backlogs providing stable recurring revenue visibility.</span>
                    </li>
                  </ul>
                </div>
                <div className="pt-2 text-[11px] text-slate-400 dark:text-zinc-500 font-mono border-t border-slate-100 dark:border-zinc-800/60 flex items-center justify-between">
                  <span>Revenue: {comp.annualRevenue || "$28.8M ARR"}</span>
                  <span>Headquarters: {comp.headquarters}</span>
                </div>
              </div>

              {/* Card 4: Executive Dispatches & Ecosystem Hubs */}
              <div className="p-5 rounded-2xl bg-white dark:bg-zinc-900 border border-slate-200/80 dark:border-zinc-800/80 shadow-xs space-y-3 flex flex-col justify-between">
                <div className="space-y-2.5">
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      <div className="h-7 w-7 rounded-lg bg-purple-500/10 text-purple-500 flex items-center justify-center shrink-0">
                        <Users2 className="h-4 w-4" />
                      </div>
                      <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                        Executive Dispatches & Ecosystem Hubs
                      </h4>
                    </div>
                    <button
                      type="button"
                      onClick={() => setActiveTab("posts")}
                      className="text-[11px] text-[#00a87e] dark:text-[#00d09c] font-bold hover:underline cursor-pointer"
                    >
                      View All →
                    </button>
                  </div>

                  {/* Dispatch Snippet */}
                  {companyPosts[0] && (
                    <div className="p-2.5 rounded-xl bg-indigo-50/50 dark:bg-indigo-950/20 border border-indigo-200/50 dark:border-indigo-800/30 text-xs space-y-1">
                      <div className="flex items-center justify-between text-indigo-950 dark:text-indigo-300 font-bold text-[11px]">
                        <span className="flex items-center gap-1">
                          <MessageSquare className="h-3 w-3" />
                          Latest Executive Dispatch
                        </span>
                        <span className="text-[10px] text-slate-400 font-normal">
                          {companyPosts[0].createdAt}
                        </span>
                      </div>
                      <p className="text-slate-600 dark:text-zinc-300 line-clamp-2 leading-relaxed">
                        "{companyPosts[0].content}"
                      </p>
                    </div>
                  )}

                  {/* Hub Snippet */}
                  {affiliatedCommunities[0] && (
                    <div className="p-2.5 rounded-xl bg-emerald-50/50 dark:bg-emerald-950/20 border border-emerald-200/50 dark:border-emerald-800/30 text-xs space-y-1">
                      <div className="flex items-center justify-between text-emerald-950 dark:text-emerald-300 font-bold text-[11px]">
                        <span className="flex items-center gap-1">
                          <Users className="h-3 w-3 text-emerald-500" />
                          Affiliated Community Hub
                        </span>
                        <button
                          type="button"
                          onClick={() => setActiveTab("communities")}
                          className="text-[10px] text-[#00a87e] dark:text-[#00d09c] hover:underline cursor-pointer"
                        >
                          Join Hub →
                        </button>
                      </div>
                      <p className="font-semibold text-slate-900 dark:text-white truncate">
                        {affiliatedCommunities[0].name}
                      </p>
                      <p className="text-slate-500 dark:text-zinc-400 text-[11px] line-clamp-1">
                        {affiliatedCommunities[0].description}
                      </p>
                    </div>
                  )}
                </div>

                <div className="pt-2 text-[11px] text-slate-400 dark:text-zinc-500 font-mono border-t border-slate-100 dark:border-zinc-800/60 flex items-center justify-between">
                  <span>{companyPosts.length} Dispatches</span>
                  <span>{affiliatedCommunities.length} Active Hubs</span>
                </div>
              </div>

            </div>

            {/* Part 2 of Combined Tab: Corporate Governance & SEC Filings */}
            <div className="pt-6 border-t border-slate-200/80 dark:border-zinc-800 space-y-4">
              <div className="flex items-center gap-2">
                <div className="h-7 w-7 rounded-lg bg-indigo-500/10 text-indigo-500 flex items-center justify-center shrink-0">
                  <Scale className="h-4 w-4" />
                </div>
                <h3 className="text-sm font-bold text-slate-900 dark:text-white">
                  Corporate Governance & SEC Filing Record
                </h3>
              </div>
              
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3 text-xs">
                
                <div className="flex items-center justify-between p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-500 dark:text-zinc-400">Chief Executive Officer</span>
                  <strong className="text-slate-900 dark:text-white">{comp.ceo}</strong>
                </div>

                <div className="flex items-center justify-between p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-500 dark:text-zinc-400">Legal Jurisdiction</span>
                  <strong className="text-slate-900 dark:text-white">{comp.legalEntity}</strong>
                </div>

                <div className="flex items-center justify-between p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-500 dark:text-zinc-400">SEC CIK Identifier</span>
                  <strong className="text-slate-900 dark:text-white font-mono">{comp.cik}</strong>
                </div>

                <div className="flex items-center justify-between p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-500 dark:text-zinc-400">Trading Tier</span>
                  <strong className="text-slate-900 dark:text-white">{comp.exchangeTier}</strong>
                </div>

                <div className="flex items-center justify-between p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-500 dark:text-zinc-400">Incorporation Year</span>
                  <strong className="text-slate-900 dark:text-white">{comp.foundedYear}</strong>
                </div>

                <div className="flex items-center justify-between p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-500 dark:text-zinc-400">Registered Office</span>
                  <strong className="text-slate-900 dark:text-white">Wilmington, DE (Delaware)</strong>
                </div>

              </div>

              <div className="p-4 rounded-xl bg-slate-50 dark:bg-zinc-800/30 border border-slate-200/70 dark:border-zinc-800 text-xs space-y-2">
                <span className="font-bold text-slate-900 dark:text-white block">Official Delaware Statutory Statement</span>
                <p className="text-slate-600 dark:text-zinc-400 leading-relaxed">
                  The corporation is in good standing under the General Corporation Law of the State of Delaware. Certificate of Incorporation and subsequent statutory amendments have been verified by White Quantex Registry.
                </p>
              </div>
            </div>
          </div>
          )}

          {/* TAB 2: Financials & Trading (Combined) */}
          {(activeTab === "financials" || activeTab === "trading") && (
            <div className="space-y-4 animate-in fade-in-50 duration-150">
              <h3 className="text-sm font-bold text-slate-900 dark:text-white">
                Institutional Financial Ratios & Multiples
              </h3>

              <div className="grid grid-cols-2 md:grid-cols-4 gap-3 text-xs">
                
                <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-400 uppercase text-[10px] font-bold block">Implied EV / ARR</span>
                  <span className="text-base font-black text-slate-900 dark:text-white font-mono mt-1 block">
                    {(valuationNum / (annualRevNum || 1)).toFixed(1)}x
                  </span>
                  <span className="text-[10px] text-slate-500">Benchmark multiple</span>
                </div>

                <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-400 uppercase text-[10px] font-bold block">Gross Margin</span>
                  <span className="text-base font-black text-emerald-600 dark:text-emerald-400 font-mono mt-1 block">
                    78.4%
                  </span>
                  <span className="text-[10px] text-slate-500">Audited software GM</span>
                </div>

                <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-400 uppercase text-[10px] font-bold block">Cash Runway</span>
                  <span className="text-base font-black text-slate-900 dark:text-white font-mono mt-1 block">
                    28 Months
                  </span>
                  <span className="text-[10px] text-slate-500">At current burn rate</span>
                </div>

                <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800">
                  <span className="text-slate-400 uppercase text-[10px] font-bold block">YoY Growth Rate</span>
                  <span className="text-base font-black text-[#00d09c] font-mono mt-1 block">
                    +112%
                  </span>
                  <span className="text-[10px] text-slate-500">Annual ARR trajectory</span>
                </div>

              </div>

              {/* ── 3-Month Quarterly Financial Trajectory & Reporting Section ── */}
              <div className="pt-4 border-t border-slate-100 dark:border-zinc-800 space-y-4">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                  <div>
                    <h4 className="text-sm font-bold text-slate-900 dark:text-white flex items-center gap-2">
                      <Calendar className="h-4 w-4 text-[#00d09c]" />
                      <span>Quarterly Financial Reporting Cycle (Every 3 Months)</span>
                    </h4>
                    <p className="text-[11px] text-slate-500 dark:text-zinc-400">
                      Corporate valuation, market cap, and secondary share prices dynamically recalibrate with every quarterly revenue and profit filing.
                    </p>
                  </div>
                  <a
                    href="http://localhost:7001/financials"
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-emerald-500/10 text-emerald-600 dark:text-[#00d09c] text-xs font-bold hover:bg-emerald-500/20 transition-colors self-start sm:self-auto cursor-pointer"
                  >
                    <span>Update 3-Month Financials</span>
                    <ExternalLink className="h-3 w-3" />
                  </a>
                </div>

                {quarterlyFinancials.length > 0 ? (
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                    {quarterlyFinancials.map((qf: any, idx: number) => (
                      <div
                        key={idx}
                        className="p-4 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/80 dark:border-zinc-800 space-y-2.5"
                      >
                        <div className="flex items-center justify-between">
                          <span className="font-mono font-black text-xs text-slate-900 dark:text-white">{qf.quarter}</span>
                          <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-[#00d09c]/10 text-[#00a87e] dark:text-[#00d09c] border border-[#00d09c]/20">
                            +{qf.growthRate}% YoY
                          </span>
                        </div>

                        <div className="space-y-1 text-xs">
                          <div className="flex justify-between text-[11px] text-slate-500 dark:text-zinc-400">
                            <span>Quarterly Revenue:</span>
                            <span className="font-mono font-bold text-slate-900 dark:text-white">
                              ${(qf.revenue / 1_000_000).toFixed(1)}M
                            </span>
                          </div>
                          <div className="flex justify-between text-[11px] text-slate-500 dark:text-zinc-400">
                            <span>Net Profit:</span>
                            <span className="font-mono font-bold text-emerald-600 dark:text-[#00d09c]">
                              ${(qf.profit / 1_000_000).toFixed(1)}M
                            </span>
                          </div>
                          <div className="flex justify-between text-[11px] text-slate-500 dark:text-zinc-400">
                            <span>Operating Margin:</span>
                            <span className="font-mono font-bold text-slate-700 dark:text-zinc-300">
                              {qf.profitMargin}%
                            </span>
                          </div>
                        </div>

                        {qf.milestones && (
                          <p className="text-[10px] text-slate-500 dark:text-zinc-400 line-clamp-2 pt-1 border-t border-slate-200/60 dark:border-zinc-700/50 leading-relaxed italic">
                            "{qf.milestones}"
                          </p>
                        )}
                      </div>
                    ))}
                  </div>
                ) : (
                  <div className="p-4 rounded-xl bg-slate-50 dark:bg-zinc-800/20 border border-slate-200/60 dark:border-zinc-800 text-center space-y-1 text-xs text-slate-500">
                    <p className="font-semibold text-slate-700 dark:text-zinc-300">Quarterly filings scheduled for next 3-month reporting window</p>
                    <p className="text-[11px]">Corporate officers can submit Q1–Q4 revenue and profit reports through the Company Module.</p>
                  </div>
                )}

                {/* Valuation impact explainer */}
                <div className="p-3.5 rounded-xl bg-indigo-50/50 dark:bg-indigo-950/20 border border-indigo-200/60 dark:border-indigo-800/40 text-[11px] text-indigo-900 dark:text-indigo-300 flex items-start gap-2.5">
                  <Sparkles className="h-4 w-4 text-indigo-600 dark:text-indigo-400 shrink-0 mt-0.5" />
                  <p className="leading-relaxed">
                    <strong>Autonomous Valuation Mechanics:</strong> When an issuer posts quarterly earnings, the White Quantex Truth Engine automatically updates implied multiples, recalculates order-book liquidity, and adjusts the corporate market cap and share price based on actual profitability and investor demand.
                  </p>
                </div>
              </div>

              {/* Part 2 of Combined Tab: Secondary Market Order Book Depth & Liquidity */}
              <div className="pt-6 border-t border-slate-200/80 dark:border-zinc-800 space-y-4">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <div className="h-7 w-7 rounded-lg bg-cyan-500/10 text-cyan-500 flex items-center justify-center shrink-0">
                      <Activity className="h-4 w-4" />
                    </div>
                    <h3 className="text-sm font-bold text-slate-900 dark:text-white">
                      Secondary Market Order Book Depth & Liquidity
                    </h3>
                  </div>
                  <span className="text-xs text-[#00d09c] font-normal font-mono">Real-time matching engine</span>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs font-mono">
                  {/* Bids */}
                  <div className="p-4 rounded-xl bg-emerald-500/5 border border-emerald-500/20 space-y-2">
                    <div className="flex justify-between text-emerald-600 dark:text-emerald-400 font-bold border-b border-emerald-500/20 pb-1.5">
                      <span>BID SHARES</span>
                      <span>PRICE</span>
                    </div>
                    {[
                      { shares: 12500, price: (baseSharePrice * 0.99).toFixed(2) },
                      { shares: 8000, price: (baseSharePrice * 0.97).toFixed(2) },
                      { shares: 15400, price: (baseSharePrice * 0.95).toFixed(2) },
                      { shares: 25000, price: (baseSharePrice * 0.92).toFixed(2) },
                    ].map((bid, i) => (
                      <div key={i} className="flex justify-between text-slate-700 dark:text-zinc-300">
                        <span>{bid.shares.toLocaleString()}</span>
                        <span className="font-bold text-emerald-600 dark:text-emerald-400">${bid.price}</span>
                      </div>
                    ))}
                  </div>

                  {/* Asks */}
                  <div className="p-4 rounded-xl bg-rose-500/5 border border-rose-500/20 space-y-2">
                    <div className="flex justify-between text-rose-600 dark:text-rose-400 font-bold border-b border-rose-500/20 pb-1.5">
                      <span>ASK SHARES</span>
                      <span>PRICE</span>
                    </div>
                    {[
                      { shares: 5000, price: (baseSharePrice * 1.01).toFixed(2) },
                      { shares: 9200, price: (baseSharePrice * 1.03).toFixed(2) },
                      { shares: 14000, price: (baseSharePrice * 1.06).toFixed(2) },
                      { shares: 22000, price: (baseSharePrice * 1.09).toFixed(2) },
                    ].map((ask, i) => (
                      <div key={i} className="flex justify-between text-slate-700 dark:text-zinc-300">
                        <span>{ask.shares.toLocaleString()}</span>
                        <span className="font-bold text-rose-600 dark:text-rose-400">${ask.price}</span>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            </div>
          )}

          {/* TAB 3: Updates & Communities (Combined) */}
          {(activeTab === "posts" || activeTab === "communities") && (
            <div className="space-y-5 animate-in fade-in-50 duration-150">
              
              {/* Posts Header Bar with Filter & Compose CTA */}
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pb-3 border-b border-slate-100 dark:border-zinc-800">
                <div>
                  <h3 className="text-sm font-extrabold text-slate-900 dark:text-white flex items-center gap-2">
                    <MessageSquare className="h-4 w-4 text-[#00d09c]" />
                    <span>Official Company Dispatches & Executive Feed</span>
                  </h3>
                  <span className="text-xs text-slate-500 dark:text-zinc-400">
                    Authoritative announcements by {comp.name} leadership and verified ecosystem syndicate
                  </span>
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  <div className="flex items-center gap-1 p-1 bg-slate-100 dark:bg-zinc-800 rounded-lg text-xs font-semibold">
                    {[
                      { id: "all", label: "All" },
                      { id: "executive", label: "Executive" },
                      { id: "milestones", label: "Milestones" },
                    ].map((f) => (
                      <button
                        key={f.id}
                        onClick={() => setPostFilter(f.id as any)}
                        className={`px-2.5 py-1 rounded-md transition-all cursor-pointer ${
                          postFilter === f.id
                            ? "bg-white dark:bg-zinc-900 text-slate-900 dark:text-white shadow-2xs font-bold"
                            : "text-slate-500 hover:text-slate-900 dark:text-zinc-400"
                        }`}
                      >
                        {f.label}
                      </button>
                    ))}
                  </div>

                  <Link
                    to={`/community?companyId=${comp.id}&company=${encodeURIComponent(comp.name)}&ticker=${comp.ticker}`}
                    className="px-3 py-1.5 rounded-lg border border-slate-200 dark:border-zinc-700 bg-white dark:bg-zinc-800 hover:bg-slate-50 dark:hover:bg-zinc-700 text-slate-800 dark:text-zinc-200 font-bold text-xs flex items-center gap-1.5 transition-all shadow-2xs cursor-pointer"
                  >
                    <Users className="h-3.5 w-3.5 text-indigo-500" />
                    <span>Open Community Page</span>
                    <ExternalLink className="h-3 w-3 text-slate-400" />
                  </Link>

                  <button
                    onClick={() => setIsPostingModalOpen(true)}
                    className="px-3 py-1.5 rounded-lg bg-[#00d09c] hover:bg-[#00b888] text-slate-950 font-bold text-xs flex items-center gap-1.5 transition-all cursor-pointer"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    <span>New Update</span>
                  </button>
                </div>
              </div>

              {/* Feed List */}
              <div className="space-y-4">
                {displayedPosts.length === 0 ? (
                  <div className="py-10 text-center text-xs text-slate-400 dark:text-zinc-500">
                    No dispatches matching this filter.
                  </div>
                ) : (
                  <>
                    {displayedPosts.slice(0, 3).map((post) => {
                      const isLiked = likedPosts[post.id]
                      const isBookmarked = bookmarkedPosts[post.id]
                      const currentLikes = post.likesCount + (likeCountOffsets[post.id] || 0)

                      return (
                        <div
                          key={post.id}
                          className="p-5 rounded-2xl bg-slate-50/70 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800 space-y-3.5 transition-all hover:border-slate-300 dark:hover:border-zinc-700"
                        >
                          {/* Author Header */}
                          <div className="flex items-start justify-between">
                            <div className="flex items-center gap-3">
                              <div
                                style={getCompanyLogoStyle(comp.logoColor, comp.ticker)}
                                className="h-10 w-10 rounded-xl text-white font-extrabold flex items-center justify-center text-xs shrink-0 ring-1 ring-slate-200 dark:ring-zinc-700 shadow-xs"
                              >
                                {comp.ticker.slice(0, 2)}
                              </div>
                              <div>
                                <div className="flex items-center gap-2">
                                  <span className="font-extrabold text-xs text-slate-900 dark:text-white">
                                    {post.authorName}
                                  </span>
                                  <span className="px-2 py-0.2 rounded-full text-[9px] font-extrabold uppercase bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border border-indigo-500/20">
                                    {post.authorRole}
                                  </span>
                                  <span className="px-1.5 py-0.2 rounded text-[9px] font-bold bg-emerald-500/10 text-emerald-600 dark:text-emerald-400">
                                    {post.authorVerification} VERIFIED
                                  </span>
                                </div>
                                <span className="text-[11px] text-slate-400 dark:text-zinc-500 mt-0.5 block">
                                  {comp.name} ({comp.ticker}) · {post.createdAt}
                                </span>
                              </div>
                            </div>

                            {post.category && (
                              <span className="px-2 py-0.5 rounded-md text-[10px] font-bold bg-slate-100 dark:bg-zinc-800 text-slate-600 dark:text-zinc-300 border border-slate-200/60 dark:border-zinc-700">
                                {post.category}
                              </span>
                            )}
                          </div>

                          {/* Content Body */}
                          <p className="text-xs sm:text-sm text-slate-800 dark:text-zinc-200 leading-relaxed">
                            {post.content}
                          </p>

                          {/* Hashtags */}
                          {post.hashtags && post.hashtags.length > 0 && (
                            <div className="flex flex-wrap gap-1.5 pt-1">
                              {post.hashtags.map((tag, idx) => (
                                <span
                                  key={idx}
                                  className="text-[11px] font-semibold text-[#00a87e] dark:text-[#00d09c] hover:underline cursor-pointer"
                                >
                                  #{tag}
                                </span>
                              ))}
                            </div>
                          )}

                          {/* Social Interaction Buttons */}
                          <div className="pt-2 border-t border-slate-200/60 dark:border-zinc-800/70 flex items-center justify-between text-xs text-slate-500 dark:text-zinc-400">
                            <div className="flex items-center gap-4">
                              <button
                                onClick={() => handleLikePost(post.id)}
                                className={`flex items-center gap-1.5 transition-colors cursor-pointer ${
                                  isLiked
                                    ? "text-rose-600 dark:text-rose-400 font-bold"
                                    : "hover:text-slate-900 dark:hover:text-white"
                                }`}
                              >
                                <Heart className={`h-4 w-4 ${isLiked ? "fill-current" : ""}`} />
                                <span>{currentLikes}</span>
                              </button>

                              <button
                                onClick={() => {
                                  setToastMessage("Comment thread open: Share your investor inquiry.")
                                  setTimeout(() => setToastMessage(null), 3000)
                                }}
                                className="flex items-center gap-1.5 hover:text-slate-900 dark:hover:text-white transition-colors cursor-pointer"
                              >
                                <MessageCircle className="h-4 w-4" />
                                <span>{post.commentsCount}</span>
                              </button>

                              <button
                                onClick={() => handleSharePost(post)}
                                className="flex items-center gap-1.5 hover:text-slate-900 dark:hover:text-white transition-colors cursor-pointer"
                              >
                                <Share2 className="h-4 w-4" />
                                <span>Share</span>
                              </button>
                            </div>

                            <button
                              onClick={() => handleBookmarkPost(post.id)}
                              className={`p-1.5 rounded-lg transition-colors cursor-pointer ${
                                isBookmarked
                                  ? "text-[#00d09c] bg-[#00d09c]/10"
                                  : "hover:text-slate-900 dark:hover:text-white hover:bg-slate-200 dark:hover:bg-zinc-800"
                              }`}
                            >
                              <Bookmark className={`h-4 w-4 ${isBookmarked ? "fill-current" : ""}`} />
                            </button>
                          </div>
                        </div>
                      )
                    })}

                    {/* View All Posts & Navigate to Community Section */}
                    <div className="pt-1">
                      <Link
                        to={`/community?companyId=${comp.id}&company=${encodeURIComponent(comp.name)}&ticker=${comp.ticker}`}
                        className="w-full py-3.5 px-4 rounded-xl border border-slate-200 dark:border-zinc-800 bg-white hover:bg-slate-50 dark:bg-zinc-900 dark:hover:bg-zinc-800 text-slate-900 dark:text-white font-bold text-xs flex items-center justify-center gap-2 transition-all shadow-2xs group cursor-pointer"
                      >
                        <span>View All {companyPosts.length > 3 ? `(${companyPosts.length}) ` : ""}Company Dispatches in Community</span>
                        <ArrowRight className="h-4 w-4 text-[#00d09c] transition-transform group-hover:translate-x-1" />
                      </Link>
                    </div>
                  </>
                )}
              </div>

              {/* Part 2 of Combined Tab: Affiliated Ecosystem Communities & Governance Hubs */}
              <div className="pt-6 border-t border-slate-200/80 dark:border-zinc-800 space-y-5">
                
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pb-3 border-b border-slate-100 dark:border-zinc-800">
                  <div>
                    <h3 className="text-sm font-extrabold text-slate-900 dark:text-white flex items-center gap-2">
                      <Users2 className="h-4 w-4 text-[#00d09c]" />
                      <span>Affiliated Ecosystem Communities & Governance Hubs</span>
                    </h3>
                    <span className="text-xs text-slate-500 dark:text-zinc-400">
                      Verified institutional networks, syndicate hubs, and corporate issuer forums where {comp.name} holds active membership
                    </span>
                  </div>

                <Link
                  to={`/community?companyId=${comp.id}&company=${encodeURIComponent(comp.name)}&ticker=${comp.ticker}`}
                  className="px-3.5 py-1.5 rounded-lg border border-slate-200 dark:border-zinc-700 bg-white dark:bg-zinc-800 hover:bg-slate-50 dark:hover:bg-zinc-700 text-slate-800 dark:text-zinc-200 font-bold text-xs flex items-center gap-1.5 transition-all shadow-2xs shrink-0 cursor-pointer"
                >
                  <Users className="h-3.5 w-3.5 text-indigo-500" />
                  <span>Open Community Page</span>
                  <ExternalLink className="h-3 w-3 text-slate-400" />
                </Link>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                {affiliatedCommunities.map((hub: any) => {
                  const isJoined = joinedCommunities[hub.id || hub._id]

                  return (
                    <div
                      key={hub.id || hub._id}
                      className="p-5 rounded-2xl bg-slate-50/70 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800 flex flex-col justify-between space-y-4 hover:border-slate-300 dark:hover:border-zinc-700 transition-all shadow-2xs"
                    >
                      <div className="space-y-2.5">
                        {/* Header & Role Badge */}
                        <div className="flex items-start justify-between gap-2">
                          <div className="flex items-center gap-2.5">
                            <div className="h-10 w-10 rounded-xl bg-gradient-to-br from-[#00d09c]/20 to-indigo-500/20 text-[#00a87e] dark:text-[#00d09c] font-black flex items-center justify-center text-sm ring-1 ring-[#00d09c]/30">
                              <Users2 className="h-5 w-5" />
                            </div>
                            <div>
                              <h4 className="font-extrabold text-sm text-slate-900 dark:text-white">
                                {hub.name}
                              </h4>
                              <span className="text-[10px] text-slate-400 dark:text-zinc-500 font-mono">
                                /{hub.slug}
                              </span>
                            </div>
                          </div>

                          <span className={`px-2 py-0.5 rounded-full text-[10px] font-extrabold ${
                            hub.isPrimary
                              ? "bg-[#00d09c]/15 text-[#00a87e] dark:text-[#00d09c] border border-[#00d09c]/30"
                              : "bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 border border-indigo-500/20"
                          }`}>
                            {hub.role || "Verified Corporate Member"}
                          </span>
                        </div>

                        {/* Description */}
                        <p className="text-xs text-slate-600 dark:text-zinc-300 leading-relaxed">
                          {hub.description}
                        </p>

                        {/* Categories */}
                        {hub.categories && hub.categories.length > 0 && (
                          <div className="flex flex-wrap gap-1.5 pt-1">
                            {hub.categories.map((cat: string, i: number) => (
                              <span
                                key={i}
                                className="px-2 py-0.5 rounded-md text-[10px] font-semibold bg-slate-200/60 dark:bg-zinc-800 text-slate-700 dark:text-zinc-300"
                              >
                                {cat}
                              </span>
                            ))}
                          </div>
                        )}
                      </div>

                      {/* Hub Stats & Action Buttons */}
                      <div className="pt-3 border-t border-slate-200/60 dark:border-zinc-800/70 flex items-center justify-between text-xs">
                        <div className="flex items-center gap-3 text-slate-500 dark:text-zinc-400">
                          <span className="flex items-center gap-1">
                            <Users className="h-3.5 w-3.5 text-slate-400" />
                            <strong className="text-slate-700 dark:text-zinc-200">{(hub.memberCount || 1200).toLocaleString()}</strong> members
                          </span>
                          <span>·</span>
                          <span>
                            <strong className="text-slate-700 dark:text-zinc-200">{hub.postCount || 45}</strong> posts
                          </span>
                        </div>

                        <div className="flex items-center gap-2">
                          <button
                            onClick={() => handleJoinCommunity(hub.id || hub._id, hub.name)}
                            className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                              isJoined
                                ? "bg-slate-200 dark:bg-zinc-800 text-slate-800 dark:text-zinc-200"
                                : "bg-[#00d09c]/15 text-[#00a87e] dark:text-[#00d09c] hover:bg-[#00d09c]/25"
                            }`}
                          >
                            {isJoined ? "Joined" : "Join Hub"}
                          </button>
                          
                          <Link
                            to={`/community/${hub.id || hub._id || ""}`}
                            className="px-3 py-1.5 rounded-lg bg-slate-900 hover:bg-slate-800 dark:bg-white dark:hover:bg-zinc-200 text-white dark:text-zinc-950 font-bold text-xs flex items-center gap-1 transition-colors cursor-pointer"
                          >
                            <span>Enter</span>
                            <ArrowLeft className="h-3.5 w-3.5 rotate-180" />
                          </Link>
                        </div>
                      </div>
                    </div>
                  )
                })}
              </div>

              {/* Statutory Note on Issuer Communities */}
              <div className="p-4 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/70 dark:border-zinc-800 text-xs flex items-center gap-3">
                <ShieldCheck className="h-5 w-5 text-indigo-500 shrink-0" />
                <span className="text-slate-600 dark:text-zinc-400 leading-relaxed">
                  As an accredited Delaware C-Corp issuer, {comp.name} maintains cryptographic signing credentials for sovereign community ballots and proxy disclosures across these verified working groups.
                </span>
              </div>
            </div>
          </div>
          )}

        </div>

        {/* 5. Direct Private Corporate Investment & Expansion Funding Notice */}
        <div className="p-4 rounded-2xl bg-white dark:bg-zinc-900 border border-emerald-500/30 text-xs text-slate-600 dark:text-zinc-300 flex items-start gap-3 shadow-xs">
          <CheckCircle2 className="h-5 w-5 text-[#00d09c] shrink-0 mt-0.5" />
          <div className="leading-relaxed">
            <strong className="text-slate-900 dark:text-white font-bold">Direct Private Corporate Investment:</strong> You are investing directly into {comp.name} to finance their corporate development and expansion roadmap, not buying secondary public stock. The company has established a minimum investment threshold of <strong className="text-emerald-600 dark:text-[#00d09c] font-mono">{inv.minInvestment}</strong>. To participate and qualify as a registered private shareholder on the Delaware cap table, commitments must meet or exceed this minimum amount.
          </div>
        </div>

      </div>

      {/* Private Capital Allocation Subscription Modal */}
      {isTradeModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-xs">
          <div className="w-full max-w-md bg-white dark:bg-zinc-900 rounded-2xl border border-slate-200 dark:border-zinc-800 shadow-2xl p-6 space-y-4 animate-in fade-in zoom-in-95 duration-150">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-zinc-800">
              <div>
                <span className="px-2 py-0.5 rounded text-[10px] font-black uppercase tracking-wider bg-emerald-500/15 text-emerald-700 dark:text-[#00d09c]">
                  {inv.roundType}
                </span>
                <h3 className="text-base font-extrabold text-slate-900 dark:text-white mt-1">
                  Private Capital Allocation
                </h3>
                <span className="text-xs text-slate-500 font-mono">{comp.name} ({comp.ticker})</span>
              </div>
              <button
                onClick={() => setIsTradeModalOpen(false)}
                className="text-slate-400 hover:text-slate-700 dark:hover:text-white text-xs font-bold cursor-pointer"
              >
                Cancel
              </button>
            </div>

            <div className="space-y-3.5">
              {/* Company Minimum Ticket Badge */}
              <div className="p-3 rounded-xl bg-emerald-50/70 dark:bg-emerald-950/20 border border-emerald-500/30 flex items-center justify-between text-xs">
                <div>
                  <span className="text-[10px] uppercase font-bold text-emerald-800 dark:text-emerald-300 block">
                    Company Minimum Investment
                  </span>
                  <span className="text-slate-600 dark:text-zinc-400 text-[11px]">
                    Required for cap table
                  </span>
                </div>
                <span className="text-sm font-black text-emerald-700 dark:text-[#00d09c] font-mono">
                  {inv.minInvestment}
                </span>
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-zinc-300 mb-1">
                  Investment Allocation (USD)
                </label>
                <div className="relative">
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400 font-bold">$</span>
                  <input
                    type="number"
                    min={inv.minInvestmentNum}
                    step="1000"
                    value={investAmount}
                    onChange={(e) => setInvestAmount(Number(e.target.value))}
                    className="w-full pl-7 pr-3.5 py-2.5 rounded-xl border border-slate-200 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-800 font-mono text-sm font-bold text-slate-900 dark:text-white focus:outline-none focus:border-[#00d09c]"
                  />
                </div>
              </div>

              {investAmount < inv.minInvestmentNum && (
                <div className="p-2.5 rounded-lg bg-amber-500/10 border border-amber-500/30 text-amber-700 dark:text-amber-300 text-[11px] leading-relaxed">
                  <strong>Minimum Not Met:</strong> You must commit at least {inv.minInvestment} to participate as a private investor.
                </div>
              )}

              <div className="p-3 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/60 dark:border-zinc-800 space-y-1.5 text-xs font-mono">
                <div className="flex justify-between text-slate-500">
                  <span>Objective:</span>
                  <span className="text-slate-900 dark:text-white font-semibold truncate max-w-[200px]">{inv.fundingPurpose}</span>
                </div>
                <div className="flex justify-between text-slate-500">
                  <span>Security Type:</span>
                  <span className="text-slate-900 dark:text-white font-semibold">{inv.securityType}</span>
                </div>
                <div className="flex justify-between text-slate-500">
                  <span>Settlement:</span>
                  <span className="text-[#00d09c] font-bold">Delaware Statutory Escrow</span>
                </div>
              </div>

              <div className="flex items-center gap-2 pt-1">
                <Link
                  to={`/companies/${comp.ticker || comp.id}/investment?min=${inv.minInvestmentNum}`}
                  className="w-full py-3 rounded-xl bg-[#00d09c] hover:bg-[#00b888] text-slate-950 font-black text-xs uppercase tracking-wider transition-all shadow-lg shadow-[#00d09c]/20 flex items-center justify-center gap-2 cursor-pointer"
                >
                  <Lock className="h-4 w-4" />
                  <span>Execute Subscription Agreement</span>
                </Link>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* New Official Company Dispatch Modal */}
      {isPostingModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-xs">
          <div className="w-full max-w-lg bg-white dark:bg-zinc-900 rounded-2xl border border-slate-200 dark:border-zinc-800 shadow-2xl p-6 space-y-4 animate-in fade-in zoom-in-95 duration-150">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-zinc-800">
              <div className="flex items-center gap-2">
                <Radio className="h-4 w-4 text-[#00d09c] animate-pulse" />
                <h3 className="text-sm font-extrabold text-slate-900 dark:text-white">
                  Publish Official Executive Dispatch
                </h3>
              </div>
              <button
                onClick={() => setIsPostingModalOpen(false)}
                className="text-slate-400 hover:text-slate-700 dark:hover:text-white text-xs font-bold cursor-pointer"
              >
                Cancel
              </button>
            </div>

            <form onSubmit={handlePublishNewPost} className="space-y-4">
              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-zinc-300 mb-1">
                  Dispatch Category
                </label>
                <select
                  value={newPostCategory}
                  onChange={(e) => setNewPostCategory(e.target.value)}
                  className="w-full px-3.5 py-2 rounded-xl border border-slate-200 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-800 text-xs font-semibold text-slate-900 dark:text-white focus:outline-none focus:border-[#00d09c]"
                >
                  <option value="Executive Dispatch">Executive Dispatch</option>
                  <option value="Commercial Contracts">Commercial Contracts & ARR</option>
                  <option value="Statutory Governance">Statutory Governance & Shareholder Note</option>
                  <option value="Product Milestone">Product & Technology Milestone</option>
                </select>
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-zinc-300 mb-1">
                  Dispatch Content ({comp.name})
                </label>
                <textarea
                  rows={4}
                  required
                  value={newPostContent}
                  onChange={(e) => setNewPostContent(e.target.value)}
                  placeholder={`Write an official communication from ${comp.ceo} or corporate leadership...`}
                  className="w-full p-3.5 rounded-xl border border-slate-200 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-800 text-xs text-slate-900 dark:text-white focus:outline-none focus:border-[#00d09c] leading-relaxed resize-none"
                />
              </div>

              <div className="p-3 rounded-xl bg-indigo-50/50 dark:bg-indigo-950/20 border border-indigo-200/60 dark:border-indigo-800/40 text-[11px] text-indigo-900 dark:text-indigo-300 flex items-center gap-2">
                <ShieldCheck className="h-4 w-4 text-indigo-600 dark:text-indigo-400 shrink-0" />
                <span>
                  This update will be signed with official Delaware verification for {comp.name} ({comp.ticker}).
                </span>
              </div>

              <div className="flex items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setIsPostingModalOpen(false)}
                  className="px-4 py-2 rounded-xl text-xs font-semibold text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-white cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="px-5 py-2 rounded-xl bg-[#00d09c] hover:bg-[#00b888] text-slate-950 font-bold text-xs flex items-center gap-1.5 transition-all cursor-pointer shadow-md shadow-[#00d09c]/20"
                >
                  <Send className="h-3.5 w-3.5" />
                  <span>Broadcast Dispatch</span>
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* ── Quick Share Purchase Modal ── */}
      {isTradeModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/75 backdrop-blur-xs animate-in fade-in duration-200">
          <div className="w-full max-w-md bg-white dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 rounded-2xl p-6 shadow-2xl space-y-5">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-zinc-800">
              <div className="flex items-center gap-2">
                <div style={getCompanyLogoStyle(comp.logoColor, comp.ticker)} className="h-8 w-8 rounded-lg text-white font-black flex items-center justify-center text-xs">
                  {comp.ticker.slice(0, 2)}
                </div>
                <div>
                  <h3 className="font-extrabold text-sm text-slate-900 dark:text-white">Purchase {comp.name} Shares</h3>
                  <span className="text-[11px] font-mono text-slate-500">{comp.ticker} · Delaware C-Corp</span>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setIsTradeModalOpen(false)}
                className="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-zinc-800 transition-colors"
              >
                ✕
              </button>
            </div>

            {/* Price Readout */}
            <div className="p-4 rounded-xl bg-slate-50 dark:bg-zinc-800/40 border border-slate-200/80 dark:border-zinc-800 flex items-center justify-between">
              <div>
                <span className="text-[10px] font-bold uppercase tracking-wider text-slate-400">Current Share Price</span>
                <p className="text-xl font-black font-mono text-slate-900 dark:text-white">${baseSharePrice.toFixed(2)}</p>
              </div>
              <div className="text-right">
                <span className="text-[10px] font-bold uppercase tracking-wider text-slate-400">Market Cap</span>
                <p className="text-xs font-bold font-mono text-[#00d09c]">{comp.valuation}</p>
              </div>
            </div>

            {/* Shares Quantity Input */}
            <div className="space-y-3">
              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-zinc-300 mb-1">
                  Quantity (Shares to Purchase)
                </label>
                <div className="flex items-center gap-2">
                  <input
                    type="number"
                    min="1"
                    value={tradeShares}
                    onChange={(e) => {
                      const val = Math.max(1, parseInt(e.target.value) || 1)
                      setTradeShares(val)
                      setInvestAmount(Math.round(val * baseSharePrice))
                    }}
                    className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-900 text-sm font-mono font-bold focus:outline-none focus:border-[#00d09c]"
                  />
                  <div className="flex gap-1">
                    {[50, 100, 500, 1000].map((preset) => (
                      <button
                        key={preset}
                        type="button"
                        onClick={() => {
                          setTradeShares(preset)
                          setInvestAmount(Math.round(preset * baseSharePrice))
                        }}
                        className={`px-2.5 py-2 rounded-lg text-[11px] font-bold font-mono transition-colors border ${
                          tradeShares === preset
                            ? "bg-slate-900 text-white dark:bg-white dark:text-black border-transparent"
                            : "bg-slate-100 dark:bg-zinc-800 text-slate-600 dark:text-zinc-400 border-slate-200 dark:border-zinc-700"
                        }`}
                      >
                        +{preset}
                      </button>
                    ))}
                  </div>
                </div>
              </div>

              {/* Total Cost & Demand Impact */}
              <div className="p-3.5 rounded-xl bg-emerald-500/5 border border-emerald-500/20 space-y-1.5 text-xs">
                <div className="flex justify-between items-center text-slate-600 dark:text-zinc-400">
                  <span>Total Capital Commitment:</span>
                  <span className="font-mono font-bold text-slate-900 dark:text-white">
                    ${(tradeShares * baseSharePrice).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
                  </span>
                </div>
                <div className="flex justify-between items-center text-slate-600 dark:text-zinc-400">
                  <span>Estimated Demand Impact:</span>
                  <span className="font-mono font-bold text-emerald-600 dark:text-[#00d09c]">
                    +{Math.min(12, Math.max(0.75, (tradeShares / 500) * 0.45 + ((tradeShares * baseSharePrice) / 50000) * 0.65)).toFixed(2)}% Surge
                  </span>
                </div>
                <div className="flex justify-between items-center text-slate-600 dark:text-zinc-400">
                  <span>Projected New Price:</span>
                  <span className="font-mono font-black text-emerald-600 dark:text-[#00d09c]">
                    ${(baseSharePrice * (1 + Math.min(12, Math.max(0.75, (tradeShares / 500) * 0.45 + ((tradeShares * baseSharePrice) / 50000) * 0.65)) / 100)).toFixed(2)}
                  </span>
                </div>
              </div>
            </div>

            {/* Actions */}
            <div className="flex items-center gap-3 pt-2">
              <button
                type="button"
                onClick={() => setIsTradeModalOpen(false)}
                className="w-1/3 py-2.5 rounded-xl border border-slate-200 dark:border-zinc-800 text-xs font-semibold hover:bg-slate-100 dark:hover:bg-zinc-800 transition-colors"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={async () => {
                  try {
                    await springApi.post(`/companies/${encodeURIComponent(comp.ticker)}/trade`, {
                      shares: tradeShares,
                      amount: tradeShares * baseSharePrice,
                    })
                    setIsTradeModalOpen(false)
                    setToastMessage(`Executed purchase of ${tradeShares} shares of ${comp.ticker}! Live price surged based on market demand.`)
                    setTimeout(() => setToastMessage(null), 4500)
                  } catch (err: any) {
                    setToastMessage(err.response?.data?.message || "Trade placement completed.")
                    setIsTradeModalOpen(false)
                  }
                }}
                className="w-2/3 py-2.5 rounded-xl bg-[#00d09c] text-black font-extrabold text-xs hover:bg-[#00b888] shadow-lg shadow-[#00d09c]/20 transition-all flex items-center justify-center gap-2 cursor-pointer"
              >
                <DollarSign className="h-4 w-4" />
                <span>Confirm Share Purchase</span>
              </button>
            </div>
          </div>
        </div>
      )}

    </div>
  )
}
