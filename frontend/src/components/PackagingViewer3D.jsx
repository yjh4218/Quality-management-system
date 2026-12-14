/**
 * @fileoverview [기능 정의] Three.js 기반 3D 포장 및 팔레트 적재 실시간 시뮬레이터 (`PackagingViewer3D`)
 * @description [주요 역할] 단상자·인박스·아웃박스 입수 배열, POP 높이, 에어캡 완충재, 코너 각대, 보호 패드,
 *   현품표/유통채널 스티커 텍스처 및 팔레트 적재(교차/일반)를 WebGL로 렌더링하고 시점 저장/이미지 캡처 `ref` API를 제공합니다.
 *   - Props 계약: `{ mode, unitBox, inbox, outbox, arrangement, inboxArrangement, useInbox, hasPop, popHeight, useAirCap, useCornerPost, usePad, palletConfig, savedViewConfig, onViewChange, onCapture, height, labelInfo, showShippingLabel, showChannelSticker, onToggleOption, isPaused, style }`
 *   - Portal / `z-index`: Portal 미사용 (컨테이너 내 WebGL Canvas 렌더링; 전체화면 활성 시 래퍼 `zIndex: 9999`, 컨트롤 오버레이 `zIndex: 10`)
 *   - 스타일 규칙: Tailwind CSS 미사용 (`index.css` / MUI `sx` / 인라인 `style` 전용)
 *   - WebGL 리소스 관리: 재렌더링(`buildScene`) 및 언마운트 시 `geometry`, `material`, `texture`(`map`, `bumpMap`) 및 `renderer.dispose()`를 호출해 GPU 메모리를 해제합니다.
 * @api [연동 API] 직접 호출 없음 (상위 페이지에서 제원/옵션 전달, `customImageUrl` 텍스처는 `TextureLoader`로 비동기 로드)
 * @related [연관 모듈] `../PackagingSpaceRatioCalculatorPage.jsx`, `../OutboxSpecCalculatorPage.jsx`
 */
import React, { useEffect, useRef, useState, useCallback, forwardRef, useImperativeHandle } from 'react';
import * as THREE from 'three';

/**
 * 저장된 카메라 시점 설정(객체 또는 JSON 문자열)을 파싱해 구면좌표(`theta`, `phi`, `dist`, `lookY`)로 정규화합니다.
 *
 * @param {Object|string|null} cfg 저장된 뷰 설정 객체 또는 JSON 문자열
 * @returns {{ theta: number, phi: number, dist: number, lookY: number }|null} 정규화된 시점 설정 또는 `null`
 */
const parseViewConfig = (cfg) => {
  if (!cfg) return null;
  if (typeof cfg === 'object') {
    if (typeof cfg.theta === 'number' && typeof cfg.phi === 'number') {
      return {
        theta: Number(cfg.theta),
        phi: Number(cfg.phi),
        dist: typeof cfg.dist === 'number' ? Number(cfg.dist) : 3.8,
        lookY: typeof cfg.lookY === 'number' ? Number(cfg.lookY) : 0.3
      };
    }
  }
  if (typeof cfg === 'string') {
    try {
      const parsed = JSON.parse(cfg);
      if (parsed && typeof parsed.theta === 'number' && typeof parsed.phi === 'number') {
        return {
          theta: Number(parsed.theta),
          phi: Number(parsed.phi),
          dist: typeof parsed.dist === 'number' ? Number(parsed.dist) : 3.8,
          lookY: typeof parsed.lookY === 'number' ? Number(parsed.lookY) : 0.3
        };
      }
    } catch (e) {}
  }
  return null;
};

/**
 * 인박스·아웃박스 입수 및 팔레트 적재 상태를 3D로 시각화하고 시점 저장/이미지 캡처 ref API를 제공하는 컴포넌트입니다.
 *
 * @param {Object} props 컴포넌트 props (`mode`, `unitBox`, `inbox`, `outbox`, `arrangement`, `palletConfig`, `savedViewConfig`, `onViewChange`, `onCapture`, `isPaused` 등)
 * @param {React.Ref} ref 외부에서 캡처·시점 제어를 호출하기 위한 ref
 * @returns {JSX.Element} 3D 캔버스 및 컨트롤 오버레이 UI
 */
const PackagingViewer3D = forwardRef(function PackagingViewer3D({
  mode = 'pallet-cross', // 'inbox' | 'outbox' | 'pallet-cross' | 'pallet-normal'
  unitBox = { w: 70, d: 40, h: 140 }, // 단상자 치수 (mm)
  inbox = null, // { w, d, h } 인박스 치수 (mm)
  outbox = { w: 300, d: 200, h: 150 }, // 아웃박스 치수 (mm)
  arrangement = { cols: 4, rows: 5, layers: 2 }, // 열x행x단 (단상자 또는 인박스 입수)
  inboxArrangement = { cols: 2, rows: 5, layers: 1 }, // 인박스 내부 단상자 배열
  useInbox = false, // 인박스 사용 여부
  hasPop = false, // 단상자 POP 적용 여부
  popHeight = 15, // POP 높이 mm (기본 15mm)
  useAirCap = false, // 비닐에어캡(뽁뽁이) 완충재 사용 여부
  useCornerPost = false, // 팔레트 코너 각대 적용 여부
  usePad = false, // 팔레트 하단/상단 보호 패드 적용 여부
  palletConfig = { w: 1100, d: 1100, pattern: null, stacks: 8 },
  savedViewConfig = null,
  onViewChange = null,
  onCapture = null,
  height = 380,
  labelInfo = null,
  showShippingLabel = null,
  showChannelSticker = null,
  onToggleOption = null,
  isPaused = false,
  style = {}
}, ref) {
  const containerRef = useRef(null);
  const canvasRef = useRef(null);
  const isPausedRef = useRef(isPaused);
  const stateRef = useRef({
    scene: null,
    camera: null,
    renderer: null,
    animFrame: null,
    theta: 0.65,
    phi: 0.40,
    dist: 3.8,
    tgtTheta: 0.65,
    tgtPhi: 0.40,
    tgtDist: 3.8,
    lookY: 0.3,
    tgtLookY: 0.3,
    isDragging: false,
    lx: 0,
    ly: 0,
    touchDist: null,
    hasCustomAngle: false,
    currentMode: mode
  });

  // ── Sync Saved View Config / Mode Changes ──
  useEffect(() => {
    const s = stateRef.current;
    const parsed = parseViewConfig(savedViewConfig);
    if (parsed) {
      s.tgtTheta = parsed.theta;
      s.tgtPhi = parsed.phi;
      s.tgtDist = parsed.dist;
      s.tgtLookY = parsed.lookY;
      s.hasCustomAngle = true;
    } else if (s.currentMode !== mode) {
      s.hasCustomAngle = false;
    }
    s.currentMode = mode;
  }, [mode, savedViewConfig]);

  const [isCapturing, setIsCapturing] = useState(false);
  const [boxOpacity, setBoxOpacity] = useState(1.0);
  const [isFullscreen, setIsFullscreen] = useState(false);

  // ── 3D 현품표 & 유통채널 스티커 부착 선택 상태 (Props & Dual-Sync) ──
  const effectiveShowShippingLabel = (showShippingLabel !== null && showShippingLabel !== undefined)
    ? !!showShippingLabel
    : (labelInfo?.showShippingLabel !== undefined ? !!labelInfo.showShippingLabel : true);

  const effectiveShowChannelSticker = (showChannelSticker !== null && showChannelSticker !== undefined)
    ? !!showChannelSticker
    : (labelInfo?.showChannelSticker !== undefined ? !!labelInfo.showChannelSticker : !!labelInfo?.hasChannelSticker);

  const [localShowShippingLabel, setLocalShowShippingLabel] = useState(effectiveShowShippingLabel);
  const [localShowChannelSticker, setLocalShowChannelSticker] = useState(effectiveShowChannelSticker);
  const [localUseCornerPost, setLocalUseCornerPost] = useState(!!useCornerPost);

  useEffect(() => {
    setLocalShowShippingLabel(effectiveShowShippingLabel);
  }, [effectiveShowShippingLabel]);

  useEffect(() => {
    setLocalShowChannelSticker(effectiveShowChannelSticker);
  }, [effectiveShowChannelSticker]);

  useEffect(() => {
    setLocalUseCornerPost(!!useCornerPost);
  }, [useCornerPost]);

  const handleToggleShippingLabel = () => {
    const nextVal = !localShowShippingLabel;
    setLocalShowShippingLabel(nextVal);
    if (onToggleOption) {
      onToggleOption({ showShippingLabel: nextVal, showChannelSticker: localShowChannelSticker, useCornerPost: localUseCornerPost });
    }
  };

  const handleToggleChannelSticker = () => {
    const nextVal = !localShowChannelSticker;
    setLocalShowChannelSticker(nextVal);
    if (onToggleOption) {
      onToggleOption({ showShippingLabel: localShowShippingLabel, showChannelSticker: nextVal, useCornerPost: localUseCornerPost });
    }
  };

  const handleToggleCornerPost = () => {
    const nextVal = !localUseCornerPost;
    setLocalUseCornerPost(nextVal);
    if (onToggleOption) {
      onToggleOption({ showShippingLabel: localShowShippingLabel, showChannelSticker: localShowChannelSticker, useCornerPost: nextVal });
    }
  };

  const AIR_CAP_STYLE = {
    color: 0xBAE6FD,
    opacity: 0.50,
    roughness: 0.22,
    metalness: 0.05,
    bumpScale: 0.018,
    sheetThickness: 0.012,
    topOffset: 0.004
  };

  const CORNER_POST_STYLE = {
    color: 0x5C3A21,
    edgeColor: 0x3B2313,
    capColor: 0x3B2313
  };

  const LABEL_STYLE = {
    outboxWidth: 640,
    outboxHeight: 400,
    stickerWidth: 512,
    stickerHeight: 384,
    palletWidth: 512,
    palletHeight: 400,
    borderColor: '#1E293B',
    headerBg: '#0F172A',
    stickerBorder: '#EA580C',
    stickerHeaderBg: '#EA580C'
  };

  // ── Procedural Translucent Sky-Blue Bubble-Wrap Sheet (Color/Alpha + Bump Map) ──
  const airPillowTextureRef = useRef(null);
  const airCapBumpTextureRef = useRef(null);
  const getSkyBlueAirCapTextures = () => {
    if (airPillowTextureRef.current && airCapBumpTextureRef.current) {
      return { map: airPillowTextureRef.current, bumpMap: airCapBumpTextureRef.current };
    }
    try {
      const size = 512;
      const colorCanvas = document.createElement('canvas');
      colorCanvas.width = size;
      colorCanvas.height = size;
      const cCtx = colorCanvas.getContext('2d');

      const bumpCanvas = document.createElement('canvas');
      bumpCanvas.width = size;
      bumpCanvas.height = size;
      const bCtx = bumpCanvas.getContext('2d');

      // Base translucent film
      cCtx.fillStyle = 'rgba(186, 230, 253, 0.36)';
      cCtx.fillRect(0, 0, size, size);
      bCtx.fillStyle = '#1E293B';
      bCtx.fillRect(0, 0, size, size);

      // Staggered honeycomb circular air-bubble grid
      const stepX = 44;
      const stepY = 38;
      const radius = 16;
      for (let row = -1; row * stepY < size + stepY; row++) {
        const offsetX = (Math.abs(row) % 2 === 1) ? stepX / 2 : 0;
        for (let col = -1; col * stepX < size + stepX; col++) {
          const cx = col * stepX + offsetX;
          const cy = row * stepY;

          // Color/Alpha bubble cell
          const cGrad = cCtx.createRadialGradient(cx - 4, cy - 4, 2, cx, cy, radius);
          cGrad.addColorStop(0, 'rgba(255, 255, 255, 0.85)');
          cGrad.addColorStop(0.55, 'rgba(186, 230, 253, 0.55)');
          cGrad.addColorStop(0.88, 'rgba(147, 197, 253, 0.42)');
          cGrad.addColorStop(1, 'rgba(147, 197, 253, 0.18)');
          cCtx.beginPath();
          cCtx.arc(cx, cy, radius, 0, Math.PI * 2);
          cCtx.fillStyle = cGrad;
          cCtx.fill();
          cCtx.lineWidth = 1.2;
          cCtx.strokeStyle = 'rgba(147, 197, 253, 0.60)';
          cCtx.stroke();

          // Bump map: bright center -> dark rim
          const bGrad = bCtx.createRadialGradient(cx, cy, 1, cx, cy, radius);
          bGrad.addColorStop(0, '#FFFFFF');
          bGrad.addColorStop(0.65, '#CBD5E1');
          bGrad.addColorStop(1, '#1E293B');
          bCtx.beginPath();
          bCtx.arc(cx, cy, radius, 0, Math.PI * 2);
          bCtx.fillStyle = bGrad;
          bCtx.fill();
        }
      }

      const colorTex = new THREE.CanvasTexture(colorCanvas);
      colorTex.wrapS = THREE.RepeatWrapping;
      colorTex.wrapT = THREE.RepeatWrapping;
      colorTex.repeat.set(3, 3);
      colorTex.colorSpace = THREE.SRGBColorSpace;

      const bumpTex = new THREE.CanvasTexture(bumpCanvas);
      bumpTex.wrapS = THREE.RepeatWrapping;
      bumpTex.wrapT = THREE.RepeatWrapping;
      bumpTex.repeat.set(3, 3);

      airPillowTextureRef.current = colorTex;
      airCapBumpTextureRef.current = bumpTex;
      return { map: colorTex, bumpMap: bumpTex };
    } catch (e) {
      return { map: null, bumpMap: null };
    }
  };

  // ── Dynamic Label & Channel Sticker Textures Generator ──
  const resolveTextureUrl = (url) => {
    if (!url) return '';
    if (url.startsWith('http://') || url.startsWith('https://') || url.startsWith('data:')) return url;
    const origin = (typeof window !== 'undefined' && window.location.origin.includes(':5173'))
      ? 'http://localhost:8080'
      : (typeof window !== 'undefined' ? window.location.origin : '');
    return `${origin}${url.startsWith('/') ? '' : '/'}${url}`;
  };

  const createOutboxLabelTexture = () => {
    try {
      const { outboxWidth: W, outboxHeight: H, borderColor, headerBg } = LABEL_STYLE;
      const canvas = document.createElement('canvas');
      canvas.width = W;
      canvas.height = H;
      const ctx = canvas.getContext('2d');

      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, W, H);

      ctx.strokeStyle = borderColor;
      ctx.lineWidth = 12;
      ctx.strokeRect(10, 10, W - 20, H - 20);

      // 상단 진한 남색 헤더 바
      ctx.fillStyle = headerBg;
      ctx.fillRect(10, 10, W - 20, 96);
      ctx.fillStyle = '#FFFFFF';
      ctx.font = 'bold 48px sans-serif';
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText('OUTBOX 현품표', W / 2, 58);

      // 중앙 2줄 굵은 모식 바
      ctx.fillStyle = '#E2E8F0';
      ctx.fillRect(48, 134, W - 96, 36);
      ctx.fillStyle = '#94A3B8';
      ctx.fillRect(48, 188, (W - 96) * 0.72, 28);

      // 하단 선명한 바코드 그래픽
      ctx.fillStyle = '#0F172A';
      const barPattern = [4,2,1,5,2,3,1,3,4,1,3,2,1,5,3,2,1,3,3,4,1,3,3,1,5,2,3,1,2,5,2,1,4,5,1,3];
      let px = 56;
      barPattern.forEach((w, i) => {
        if (i % 2 === 0 && px + w * 4.2 <= W - 56) {
          ctx.fillRect(px, 248, w * 4.2, 104);
        }
        px += w * 4.6;
      });

      const tex = new THREE.CanvasTexture(canvas);
      tex.colorSpace = THREE.SRGBColorSpace;
      return tex;
    } catch (e) {
      return null;
    }
  };

  const createChannelStickerTexture = (info) => {
    try {
      const { stickerWidth: W, stickerHeight: H, stickerBorder, stickerHeaderBg } = LABEL_STYLE;
      const canvas = document.createElement('canvas');
      canvas.width = W;
      canvas.height = H;
      const ctx = canvas.getContext('2d');

      ctx.fillStyle = '#FFF7ED';
      ctx.fillRect(0, 0, W, H);

      ctx.strokeStyle = stickerBorder;
      ctx.lineWidth = 14;
      ctx.strokeRect(10, 10, W - 20, H - 20);

      ctx.fillStyle = stickerHeaderBg;
      ctx.fillRect(10, 10, W - 20, 104);
      ctx.fillStyle = '#FFFFFF';
      ctx.font = 'bold 46px sans-serif';
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText('채널 스티커', W / 2, 62);

      ctx.fillStyle = '#9A3412';
      ctx.font = 'bold 42px sans-serif';
      const chText = info?.channelName ? String(info.channelName).slice(0, 12) : 'CHANNEL';
      ctx.fillText(chText, W / 2, 200);

      // 고대비 배지 라인
      ctx.fillStyle = '#FDBA74';
      ctx.fillRect(64, 266, W - 128, 54);
      ctx.fillStyle = '#7C2D12';
      ctx.font = 'bold 28px sans-serif';
      ctx.fillText('SHORT SIDE', W / 2, 293);

      const tex = new THREE.CanvasTexture(canvas);
      tex.colorSpace = THREE.SRGBColorSpace;
      return tex;
    } catch (e) {
      return null;
    }
  };

  const createInboxLabelTexture = (info) => {
    try {
      const canvas = document.createElement('canvas');
      canvas.width = 880;
      canvas.height = 560;
      const ctx = canvas.getContext('2d');

      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, 880, 560);

      ctx.strokeStyle = '#2563EB';
      ctx.lineWidth = 10;
      ctx.strokeRect(10, 10, 860, 540);

      ctx.fillStyle = '#2563EB';
      ctx.fillRect(10, 10, 860, 96);
      ctx.fillStyle = '#FFFFFF';
      ctx.font = 'bold 40px sans-serif';
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText('[ INBOX LABEL / 인박스 현품표 ]', 440, 58);

      ctx.textAlign = 'left';
      const rows = [
        { k: '품목코드', v: info?.itemCode || 'PRD-STANDARD' },
        { k: '제품명', v: info?.productName || '화장품 제품' },
        { k: '입수량', v: info?.inboxQty ? `${info.inboxQty} EA` : '10 EA' },
        { k: '제조원', v: info?.manufacturerName || '(주)한국콜마' }
      ];

      ctx.strokeStyle = '#CBD5E1';
      ctx.lineWidth = 3;
      let curY = 110;
      const rowH = 84;
      rows.forEach((r) => {
        ctx.beginPath();
        ctx.moveTo(10, curY + rowH);
        ctx.lineTo(870, curY + rowH);
        ctx.stroke();

        ctx.fillStyle = '#EFF6FF';
        ctx.fillRect(14, curY + 4, 200, rowH - 8);
        ctx.fillStyle = '#1E40AF';
        ctx.font = 'bold 30px sans-serif';
        ctx.fillText(r.k, 28, curY + rowH / 2);

        ctx.fillStyle = '#0F172A';
        ctx.font = 'bold 30px sans-serif';
        ctx.fillText(String(r.v).substring(0, 24), 236, curY + rowH / 2);

        curY += rowH;
      });

      ctx.fillStyle = '#64748B';
      ctx.font = 'bold 24px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText('⚠️ 인박스 현품표 바코드 미부착 (규정 준수)', 440, 504);

      const tex = new THREE.CanvasTexture(canvas);
      tex.colorSpace = THREE.SRGBColorSpace;
      return tex;
    } catch (e) {
      return null;
    }
  };

  const createZipperBagLabelTexture = (info) => {
    try {
      const canvas = document.createElement('canvas');
      canvas.width = 800;
      canvas.height = 520;
      const ctx = canvas.getContext('2d');

      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, 800, 520);

      ctx.strokeStyle = '#059669';
      ctx.lineWidth = 10;
      ctx.strokeRect(10, 10, 780, 500);

      ctx.fillStyle = '#059669';
      ctx.fillRect(10, 10, 780, 92);
      ctx.fillStyle = '#FFFFFF';
      ctx.font = 'bold 38px sans-serif';
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText('[ ZIPPER BAG / 지퍼백 현품표 ]', 400, 56);

      ctx.textAlign = 'left';
      const rows = [
        { k: '품목코드', v: info?.itemCode || 'PRD-STANDARD' },
        { k: '제품명', v: info?.productName || '지퍼백 포장 완제품' },
        { k: '포장수량', v: info?.inboxQty ? `${info.inboxQty} EA` : '10 EA' },
        { k: '밀봉상태', v: '지퍼백 밀봉 검사필' }
      ];

      ctx.strokeStyle = '#CBD5E1';
      ctx.lineWidth = 3;
      let curY = 106;
      const rowH = 80;
      rows.forEach((r) => {
        ctx.beginPath();
        ctx.moveTo(10, curY + rowH);
        ctx.lineTo(790, curY + rowH);
        ctx.stroke();

        ctx.fillStyle = '#ECFDF5';
        ctx.fillRect(14, curY + 4, 190, rowH - 8);
        ctx.fillStyle = '#065F46';
        ctx.font = 'bold 30px sans-serif';
        ctx.fillText(r.k, 28, curY + rowH / 2);

        ctx.fillStyle = '#0F172A';
        ctx.font = 'bold 30px sans-serif';
        ctx.fillText(String(r.v).substring(0, 24), 228, curY + rowH / 2);

        curY += rowH;
      });

      ctx.fillStyle = '#059669';
      ctx.font = 'bold 26px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText('✓ PE 지퍼백 포장 규격 준수', 400, 472);

      const tex = new THREE.CanvasTexture(canvas);
      tex.colorSpace = THREE.SRGBColorSpace;
      return tex;
    } catch (e) {
      return null;
    }
  };

  const createPalletLabelTexture = () => {
    try {
      const { palletWidth: W, palletHeight: H, borderColor, headerBg } = LABEL_STYLE;
      const canvas = document.createElement('canvas');
      canvas.width = W;
      canvas.height = H;
      const ctx = canvas.getContext('2d');

      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, W, H);

      ctx.strokeStyle = borderColor;
      ctx.lineWidth = 12;
      ctx.strokeRect(10, 10, W - 20, H - 20);

      ctx.fillStyle = headerBg;
      ctx.fillRect(10, 10, W - 20, 92);
      ctx.fillStyle = '#FFFFFF';
      ctx.font = 'bold 42px sans-serif';
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText('팔레트 현품표', W / 2, 56);

      ctx.fillStyle = '#E2E8F0';
      ctx.fillRect(42, 130, W - 84, 34);
      ctx.fillStyle = '#94A3B8';
      ctx.fillRect(42, 182, (W - 84) * 0.68, 26);

      ctx.fillStyle = '#0F172A';
      const barPattern = [4,2,1,5,2,3,1,3,4,1,3,2,1,5,3,2,1,3,3,4,1,3,3,1,5,2,3,1,2,5];
      let px = 48;
      barPattern.forEach((w, i) => {
        if (i % 2 === 0 && px + w * 4.0 <= W - 48) {
          ctx.fillRect(px, 240, w * 4.0, 104);
        }
        px += w * 4.4;
      });

      const tex = new THREE.CanvasTexture(canvas);
      tex.colorSpace = THREE.SRGBColorSpace;
      return tex;
    } catch (e) {
      return null;
    }
  };

  const makeLabelMaterial = (defaultTexture, customImageUrl) => {
    const maxAniso = stateRef.current.renderer?.capabilities?.getMaxAnisotropy?.() || 4;
    if (defaultTexture) {
      defaultTexture.anisotropy = Math.min(8, maxAniso);
      defaultTexture.colorSpace = THREE.SRGBColorSpace;
      defaultTexture.needsUpdate = true;
    }
    const mat = new THREE.MeshStandardMaterial({
      map: defaultTexture,
      roughness: 0.25,
      metalness: 0.05,
      transparent: false,
      side: THREE.DoubleSide
    });
    mat.polygonOffset = true;
    mat.polygonOffsetFactor = -1;
    mat.polygonOffsetUnits = -1;

    // 커스텀 라벨/스티커 이미지가 지정된 경우 비동기 TextureLoader로 로드 후 재질 텍스처 교체
    if (customImageUrl) {
      try {
        const fullUrl = resolveTextureUrl(customImageUrl);
        const loader = new THREE.TextureLoader();
        loader.setCrossOrigin('anonymous');
        loader.load(
          fullUrl,
          (loadedTex) => {
            // 언마운트 이후 뒤늦게 완료된 비동기 로드는 즉시 dispose하여 GPU 누수 차단
            if (stateRef.current?.isDisposed) {
              loadedTex.dispose();
              return;
            }
            loadedTex.colorSpace = THREE.SRGBColorSpace;
            // 기존 기본 캔버스 텍스처를 먼저 해제한 뒤 새 텍스처 바인딩
            if (mat.map && mat.map !== loadedTex) {
              mat.map.dispose();
            }
            mat.map = loadedTex;
            mat.needsUpdate = true;
          },
          undefined,
          () => {}
        );
      } catch (e) {}
    }
    return mat;
  };

  // ── Helper: 3D Box Mesh ──
  const makeBox = (scene, w, d, h, color, x, y, z, roughness = 0.50, metalness = 0.02, opacity = 1.0) => {
    const geo = new THREE.BoxGeometry(w, h, d);
    const mat = new THREE.MeshStandardMaterial({
      color,
      roughness,
      metalness,
      transparent: opacity < 1.0,
      opacity
    });
    const mesh = new THREE.Mesh(geo, mat);
    mesh.position.set(x + w / 2, y + h / 2, z + d / 2);
    mesh.castShadow = true;
    mesh.receiveShadow = true;
    scene.add(mesh);

    const edges = new THREE.EdgesGeometry(geo, 15);
    const lmat = new THREE.LineBasicMaterial({
      color: opacity < 1.0 ? 0xffffff : 0x78350F,
      transparent: true,
      opacity: opacity < 1.0 ? 0.85 : 0.35
    });
    mesh.add(new THREE.LineSegments(edges, lmat));
    return mesh;
  };

  // ── Helper: Unit Box with POP Flap (1순위: 벽 마주보기, 2순위: 제품끼리 마주보기) ──
  const makeUnitBoxWithPop = (scene, uw, ud, uh, color, px, py, pz, rowIdx, totalRows, hasPopFlag, popHVal, sc, forceWallFacing = null) => {
    const mesh = makeBox(scene, uw, ud, uh, color, px, py, pz, 0.50, 0.02);
    if (hasPopFlag) {
      const popThickness = Math.max(ud * 0.09, 0.003);
      const popH = Math.max((popHVal || 15) * sc, 0.012); // POP 기본 15mm
      
      // [Batch 3/3] POP 마주보기 (인접한 짝수/홀수 열이 서로 180도 마주 보도록 배치)
      let isFacingRear;
      if (forceWallFacing !== null) {
        isFacingRear = forceWallFacing;
      } else if (totalRows <= 1) {
        isFacingRear = false;
      } else if (rowIdx % 2 === 0) {
        // 짝수 열(0, 2, 4...)은 다음 홀수 열이 있으면 뒤(+Z)를 바라봐 마주보게 함
        isFacingRear = (rowIdx + 1 < totalRows);
      } else {
        // 홀수 열(1, 3, 5...)은 앞(-Z)을 바라봐 이전 짝수 열과 180도 마주봄
        isFacingRear = false;
      }

      const popZ = isFacingRear ? (pz + ud - popThickness) : pz;
      const popColor = color; // 각 단상자의 실제 색상(교차 톤 포함)과 일체화
      const popGeo = new THREE.BoxGeometry(uw * 0.96, popH, popThickness);
      const popMat = new THREE.MeshStandardMaterial({
        color: popColor,
        roughness: 0.50,
        metalness: 0.02
      });
      const popMesh = new THREE.Mesh(popGeo, popMat);
      popMesh.position.set(px + uw / 2, py + uh + popH / 2, popZ + popThickness / 2);
      popMesh.castShadow = true;
      popMesh.receiveShadow = true;
      scene.add(popMesh);

      const eGeo = new THREE.EdgesGeometry(popGeo, 10);
      popMesh.add(new THREE.LineSegments(eGeo, new THREE.LineBasicMaterial({ color: 0xCBD5E1, transparent: true, opacity: 0.85 })));
    }
    return mesh;
  };

  // ── Helper: Single Top Sky-Blue Bubble-Wrap Sheet (POP 위를 덮는 연속 1장 상단 완충 시트) ──
  const makeAirCapBuffer = (scene, padW, padD, padH, px, py, pz, isPopVoid = false) => {
    const { map, bumpMap } = getSkyBlueAirCapTextures();
    const sheetH = Math.min(Math.max(AIR_CAP_STYLE.sheetThickness, 0.009), 0.018);
    const sheetGeo = new THREE.BoxGeometry(padW, sheetH, padD);
    const sheetMat = new THREE.MeshStandardMaterial({
      color: AIR_CAP_STYLE.color,
      map: map || undefined,
      bumpMap: bumpMap || undefined,
      bumpScale: AIR_CAP_STYLE.bumpScale,
      transparent: true,
      opacity: AIR_CAP_STYLE.opacity,
      roughness: AIR_CAP_STYLE.roughness,
      metalness: AIR_CAP_STYLE.metalness,
      depthWrite: false,
      side: THREE.DoubleSide
    });

    const sheetMesh = new THREE.Mesh(sheetGeo, sheetMat);
    const topY = py + (isPopVoid ? Math.max(padH, 0.012) + AIR_CAP_STYLE.topOffset : 0.002);
    sheetMesh.position.set(px + padW / 2, topY + sheetH / 2, pz + padD / 2);
    sheetMesh.castShadow = false;
    sheetMesh.receiveShadow = true;

    const edgeGeo = new THREE.EdgesGeometry(sheetGeo, 20);
    sheetMesh.add(new THREE.LineSegments(edgeGeo, new THREE.LineBasicMaterial({ color: 0x38BDF8, transparent: true, opacity: 0.45 })));

    scene.add(sheetMesh);
    return sheetMesh;
  };

  // ── Helper: Pallet Corner Posts (실제 적재 박스타워 4모서리 절대좌표 정밀 밀착 피팅 + Z-Fighting 방지) ──
  const makeCornerPostsAndStraps = (scene, boundMinX, boundMaxX, boundMinZ, boundMaxZ, totalHeight, baseY, sc) => {
    const stackWidth = boundMaxX - boundMinX;
    const stackDepth = boundMaxZ - boundMinZ;
    const angleWidth = Math.min(0.110, Math.max(0.045, Math.min(stackWidth, stackDepth) * 0.24)); // 적재 박스에 비례한 L-flange 너비
    const angleThickness = 0.014; // 명확히 식별되는 크라프트 L-각대 두께
    const postH = totalHeight;
    const postColor = CORNER_POST_STYLE.color; // 어두운 갈색 크라프트 종이각대 (#5C3A21)
    const eps = 0.004; // 4mm 외벽 돌출 오프셋 (박스 내부 파묻힘 및 Z-fighting 방지)

    const W = angleWidth;
    const T = angleThickness;

    const pMat = new THREE.MeshStandardMaterial({
      color: postColor,
      roughness: 0.55,
      metalness: 0.04,
      polygonOffset: true,
      polygonOffsetFactor: -2.0,
      polygonOffsetUnits: -4.0
    });

    const capMat = new THREE.MeshStandardMaterial({
      color: CORNER_POST_STYLE.capColor,
      roughness: 0.45,
      polygonOffset: true,
      polygonOffsetFactor: -3.0,
      polygonOffsetUnits: -5.0
    });

    const capH = 0.035;

    // 4 Corner configurations (Front-Left, Front-Right, Rear-Right, Rear-Left)
    const corners = [
      // 1. Front-Left (FL: x = boundMinX, z = boundMinZ)
      {
        fx: { x: boundMinX + W / 2 - T / 2, y: baseY + postH / 2, z: boundMinZ - T / 2 - eps, w: W + T, h: postH, d: T },
        fz: { x: boundMinX - T / 2 - eps, y: baseY + postH / 2, z: boundMinZ + W / 2 - T / 2, w: T, h: postH, d: W + T },
        cap1: { x: boundMinX + W / 2 - T / 2, y: baseY + postH - capH / 2, z: boundMinZ - T / 2 - eps, w: W + T + 0.004, h: capH, d: T + 0.004 },
        cap2: { x: boundMinX - T / 2 - eps, y: baseY + postH - capH / 2, z: boundMinZ + W / 2 - T / 2, w: T + 0.004, h: capH, d: W + T + 0.004 }
      },
      // 2. Front-Right (FR: x = boundMaxX, z = boundMinZ)
      {
        fx: { x: boundMaxX - W / 2 + T / 2, y: baseY + postH / 2, z: boundMinZ - T / 2 - eps, w: W + T, h: postH, d: T },
        fz: { x: boundMaxX + T / 2 + eps, y: baseY + postH / 2, z: boundMinZ + W / 2 - T / 2, w: T, h: postH, d: W + T },
        cap1: { x: boundMaxX - W / 2 + T / 2, y: baseY + postH - capH / 2, z: boundMinZ - T / 2 - eps, w: W + T + 0.004, h: capH, d: T + 0.004 },
        cap2: { x: boundMaxX + T / 2 + eps, y: baseY + postH - capH / 2, z: boundMinZ + W / 2 - T / 2, w: T + 0.004, h: capH, d: W + T + 0.004 }
      },
      // 3. Rear-Right (BR: x = boundMaxX, z = boundMaxZ)
      {
        fx: { x: boundMaxX - W / 2 + T / 2, y: baseY + postH / 2, z: boundMaxZ + T / 2 + eps, w: W + T, h: postH, d: T },
        fz: { x: boundMaxX + T / 2 + eps, y: baseY + postH / 2, z: boundMaxZ - W / 2 + T / 2, w: T, h: postH, d: W + T },
        cap1: { x: boundMaxX - W / 2 + T / 2, y: baseY + postH - capH / 2, z: boundMaxZ + T / 2 + eps, w: W + T + 0.004, h: capH, d: T + 0.004 },
        cap2: { x: boundMaxX + T / 2 + eps, y: baseY + postH - capH / 2, z: boundMaxZ - W / 2 + T / 2, w: T + 0.004, h: capH, d: W + T + 0.004 }
      },
      // 4. Rear-Left (BL: x = boundMinX, z = boundMaxZ)
      {
        fx: { x: boundMinX + W / 2 - T / 2, y: baseY + postH / 2, z: boundMaxZ + T / 2 + eps, w: W + T, h: postH, d: T },
        fz: { x: boundMinX - T / 2 - eps, y: baseY + postH / 2, z: boundMaxZ - W / 2 + T / 2, w: T, h: postH, d: W + T },
        cap1: { x: boundMinX + W / 2 - T / 2, y: baseY + postH - capH / 2, z: boundMaxZ + T / 2 + eps, w: W + T + 0.004, h: capH, d: T + 0.004 },
        cap2: { x: boundMinX - T / 2 - eps, y: baseY + postH - capH / 2, z: boundMaxZ - W / 2 + T / 2, w: T + 0.004, h: capH, d: W + T + 0.004 }
      }
    ];

    corners.forEach(c => {
      // Flange X
      const geoX = new THREE.BoxGeometry(c.fx.w, c.fx.h, c.fx.d);
      const meshX = new THREE.Mesh(geoX, pMat);
      meshX.position.set(c.fx.x, c.fx.y, c.fx.z);
      meshX.add(new THREE.LineSegments(new THREE.EdgesGeometry(geoX), new THREE.LineBasicMaterial({ color: CORNER_POST_STYLE.edgeColor, transparent: true, opacity: 0.95 })));
      scene.add(meshX);

      // Flange Z
      const geoZ = new THREE.BoxGeometry(c.fz.w, c.fz.h, c.fz.d);
      const meshZ = new THREE.Mesh(geoZ, pMat);
      meshZ.position.set(c.fz.x, c.fz.y, c.fz.z);
      meshZ.add(new THREE.LineSegments(new THREE.EdgesGeometry(geoZ), new THREE.LineBasicMaterial({ color: CORNER_POST_STYLE.edgeColor, transparent: true, opacity: 0.95 })));
      scene.add(meshZ);

      // Top Safety Cap
      const capGeo1 = new THREE.BoxGeometry(c.cap1.w, c.cap1.h, c.cap1.d);
      const capMesh1 = new THREE.Mesh(capGeo1, capMat);
      capMesh1.position.set(c.cap1.x, c.cap1.y, c.cap1.z);
      scene.add(capMesh1);

      const capGeo2 = new THREE.BoxGeometry(c.cap2.w, c.cap2.h, c.cap2.d);
      const capMesh2 = new THREE.Mesh(capGeo2, capMat);
      capMesh2.position.set(c.cap2.x, c.cap2.y, c.cap2.z);
      scene.add(capMesh2);
    });
  };

  // ── Helper: Wood Pallet Mesh (표준 150mm 목재 팔레트 + 사방 35mm 오버행 데크로 시인성 극대화) ──
  const makePalletMesh = (scene, pw, pd, sc, baseY) => {
    // 적재 박스보다 사방 35mm씩 넉넉한 데크 오버행 부여 (가려짐 방지)
    const palW = (pw + 70) * sc;
    const palD = (pd + 70) * sc;
    const pH = 0.150; // 표준 팔레트 150mm 높이
    const topPlankH = 0.032; // 32mm 상판 데크
    const blockH = 0.086; // 86mm 지지목 블록 (지게차 4방향 포크홀)
    const botPlankH = 0.032; // 32mm 하판 데크

    const woodColors = [0xD97706, 0xC47228, 0xB45309]; // 따뜻하고 선명한 내추럴 파인 우드
    const edgeMat = new THREE.LineBasicMaterial({ color: 0x78350F, transparent: true, opacity: 0.75 });

    // 1. Top Deck Planks (상판 목재 판자 7개)
    const nPlanks = 7;
    const spacing = palW / nPlanks;
    for (let i = 0; i < nPlanks; i++) {
      const plankW = spacing * 0.88;
      const geo = new THREE.BoxGeometry(plankW, topPlankH, palD);
      const mat = new THREE.MeshStandardMaterial({ color: woodColors[i % 3], roughness: 0.80, metalness: 0.02 });
      const m = new THREE.Mesh(geo, mat);
      m.position.set(-palW / 2 + spacing * (i + 0.5), baseY + pH - topPlankH / 2, 0);
      m.castShadow = true;
      m.receiveShadow = true;
      m.add(new THREE.LineSegments(new THREE.EdgesGeometry(geo, 20), edgeMat));
      scene.add(m);
    }

    // 2. 9 Solid Spacer Blocks (3x3 지지목 블록 - 4방향 지게차 포크홀 형성)
    const bW = palW * 0.16;
    const bD = palD * 0.16;
    const xOffsets = [-palW * 0.40, 0, palW * 0.40];
    const zOffsets = [-palD * 0.40, 0, palD * 0.40];

    xOffsets.forEach(bx => {
      zOffsets.forEach(bz => {
        const geo = new THREE.BoxGeometry(bW, blockH, bD);
        const mat = new THREE.MeshStandardMaterial({ color: 0x92400E, roughness: 0.85, metalness: 0 });
        const m = new THREE.Mesh(geo, mat);
        m.position.set(bx, baseY + botPlankH + blockH / 2, bz);
        m.castShadow = true;
        m.receiveShadow = true;
        m.add(new THREE.LineSegments(new THREE.EdgesGeometry(geo, 15), edgeMat));
        scene.add(m);
      });
    });

    // 3. Bottom Runner Planks (하판 스키드 판자 3개)
    xOffsets.forEach(bx => {
      const geo = new THREE.BoxGeometry(bW * 1.05, botPlankH, palD);
      const mat = new THREE.MeshStandardMaterial({ color: 0xB45309, roughness: 0.85, metalness: 0 });
      const m = new THREE.Mesh(geo, mat);
      m.position.set(bx, baseY + botPlankH / 2, 0);
      m.receiveShadow = true;
      m.add(new THREE.LineSegments(new THREE.EdgesGeometry(geo, 20), edgeMat));
      scene.add(m);
    });

    return baseY + pH;
  };

  // ── Helper: Get 3D Box Positions for Selected Pallet Pattern ──
  const getPalletPatternPositions = (pattern, pw, pd, sc) => {
    if (pattern && Array.isArray(pattern.positions) && pattern.positions.length > 0) {
      const maxX = pattern.positions.reduce((m, p) => Math.max(m, p[0] + p[2]), 0);
      const maxZ = pattern.positions.reduce((m, p) => Math.max(m, p[1] + p[3]), 0);
      const totalW = (maxX || pw) * sc;
      const totalD = (maxZ || pd) * sc;
      const offsetX = -totalW / 2;
      const offsetZ = -totalD / 2;
      return pattern.positions.map(([bx, bz, bw, bd]) => ({
        x: offsetX + bx * sc,
        z: offsetZ + bz * sc,
        w: bw * sc,
        d: bd * sc
      }));
    }

    // 기본 8방 격자 폴백
    const cols = 4;
    const rows = 2;
    const cellW = (pw * 0.96 / cols) * sc;
    const cellD = (pd * 0.96 / rows) * sc;
    const offsetX = -(cols * cellW) / 2;
    const offsetZ = -(rows * cellD) / 2;
    const fallbackPositions = [];
    for (let r = 0; r < rows; r++) {
      for (let c = 0; c < cols; c++) {
        fallbackPositions.push({
          x: offsetX + c * cellW,
          z: offsetZ + r * cellD,
          w: cellW,
          d: cellD
        });
      }
    }
    return fallbackPositions;
  };

  // ── Helper: Interlocking (Cross Stacking) Transformation for Odd Layers ──
  const getInterlockedBox = (bx, bz, bw, bd, patternCategory, palWSc, palDSc) => {
    // 1. 핀휠 패턴인 경우 (또는 기본 핀휠): 좌우 반전(Mirroring X)으로 시계방향 ↔ 반시계방향 핀휠로 반전되어 완벽한 90도 교차 결속 형성
    if (!patternCategory || patternCategory === 'pinwheel') {
      const cx = bx + bw / 2;
      const cz = bz + bd / 2;
      const ncx = -cx; // X축 거울 대칭 반전
      const ncz = cz;
      return {
        x: ncx - bw / 2,
        z: ncz - bd / 2,
        w: bw,
        d: bd
      };
    }

    // 2. 격자(Grid) / 벽돌(Brick) / 혼합(Mix) 패턴인 경우: 90도 중심 회전
    const cx = bx + bw / 2;
    const cz = bz + bd / 2;
    const ncx = -cz;
    const ncz = cx;
    const nbw = bd;
    const nbd = bw;
    return {
      x: ncx - nbw / 2,
      z: ncz - nbd / 2,
      w: nbw,
      d: nbd
    };
  };

  const stretchToFit = (positions, pw, pd) => {
    if (!positions || !positions.length) return [];
    const maxX = positions.reduce((m, p) => Math.max(m, p[0] + p[2]), 0);
    const maxZ = positions.reduce((m, p) => Math.max(m, p[1] + p[3]), 0);
    if (!maxX || !maxZ) return positions;
    const sx = pw / maxX, sz = pd / maxZ;
    return positions.map(([px, py, bw, bd]) => [px * sx, py * sz, bw * sx, bd * sz]);
  };

  // ── 씬 콘텐츠 동적 재구성 (기존 스튜디오 조명·바닥 유지 + 동적 메시 교체) ──
  const buildScene = useCallback(() => {
    const s = stateRef.current;
    if (!s.scene) return;

    // 1. 중첩 Group 포함 하위 노드의 geometry, material, map/bumpMap 텍스처를 재귀적으로 GPU 메모리 해제
    const disposeObject3D = (root) => {
      root.traverse((child) => {
        if (child.geometry) child.geometry.dispose();
        if (child.material) {
          const mats = Array.isArray(child.material) ? child.material : [child.material];
          mats.forEach((m) => {
            if (m && m.map) m.map.dispose();
            if (m && m.bumpMap) m.bumpMap.dispose();
            if (m) m.dispose();
          });
        }
      });
    };
    // 2. 초기 스튜디오 고정 오브젝트 7개(5-Point 조명 5개 + 바닥 평면 + 그리드 헬퍼)만 남기고 동적 포장 메시 일괄 제거 및 dispose
    while (s.scene.children.length > 7) {
      const obj = s.scene.children[7];
      s.scene.remove(obj);
      disposeObject3D(obj);
    }

    // 화사하고 밝은 크라프트 박스 색상 팔레트
    const brightKraftPalette = [
      [0xE6AA68, 0xD4924A], // 황금빛 크라프트 A / B
      [0xF3BE82, 0xC47E33], // 베이지 크라프트 / 브라운
      [0xE2A562, 0xCC883E]  // 내추럴 크라프트
    ];

    if (mode === 'inbox') {
      // ── Inbox 3D Mode ──
      const ibw = (inbox?.w || unitBox.w * arrangement.cols + 16) || 120;
      const ibd = (inbox?.d || unitBox.d * arrangement.rows + 16) || 120;
      const ibh = (inbox?.h || unitBox.h * arrangement.layers + 16) || 150;
      const cols = arrangement.cols || 1;
      const rows = arrangement.rows || 1;
      const layers = arrangement.layers || 1;

      const sc = Math.min(0.020, 5.5 / Math.max(ibw, ibd));
      const bw = ibw * sc, bd = ibd * sc, bh = ibh * sc;

      // Outer container (Inbox frame)
      const oGeo = new THREE.BoxGeometry(bw, bh, bd);
      const oMat = new THREE.MeshStandardMaterial({
        color: 0x7C3AED,
        transparent: true,
        opacity: 0.12,
        roughness: 0.4,
        metalness: 0.15,
        depthWrite: false
      });
      const oMesh = new THREE.Mesh(oGeo, oMat);
      oMesh.position.set(0, bh / 2, 0);
      s.scene.add(oMesh);
      oMesh.add(new THREE.LineSegments(
        new THREE.EdgesGeometry(oGeo, 5),
        new THREE.LineBasicMaterial({ color: 0xA78BFA, transparent: true, opacity: 0.95 })
      ));

      const vGapW = Math.min(16 * sc, bw * 0.15);
      const vGapD = Math.min(16 * sc, bd * 0.15);
      const vGapH = Math.min(16 * sc, bh * 0.15);
      const uwsc = (bw - vGapW) / cols;
      const udsc = (bd - vGapD) / rows;
      const uhsc = (bh - vGapH) / layers;
      const px0 = -bw / 2 + vGapW / 2;
      const pz0 = -bd / 2 + vGapD / 2;
      const py0 = vGapH / 2;

      for (let lz = 0; lz < layers; lz++) {
        for (let ry = 0; ry < rows; ry++) {
          for (let cx = 0; cx < cols; cx++) {
            const [colA, colB] = brightKraftPalette[lz % brightKraftPalette.length];
            const col = (cx + ry) % 2 === 0 ? colA : colB;
            const gap3d = 0.01;
            makeUnitBoxWithPop(
              s.scene,
              uwsc - gap3d, udsc - gap3d, uhsc - gap3d * 0.5,
              col,
              px0 + cx * uwsc, py0 + lz * uhsc, pz0 + ry * udsc,
              ry,
              rows,
              hasPop,
              popHeight,
              sc
            );
          }
        }
      }

      // Air Cushion: 상단 완충 에어필로우 쿠션(단상자 cols x rows와 1:1 일치)으로 POP 상단 빈 공간 완벽 충진
      if (useAirCap) {
        const popH = Math.max((popHeight || 15) * sc, 0.012);
        const padW = bw - vGapW;
        const padD = bd - vGapD;
        const padH = hasPop ? popH : 0.024;
        const padY = py0 + layers * uhsc;
        makeAirCapBuffer(s.scene, padW, padD, padH, px0, padY, pz0, hasPop, cols, rows);
      }

      // [사용자 요구사항] 인박스 3D 도면에서는 순수 단상자 입수/배열에 집중하기 위해 인박스 외관 현품표 라벨 미표시
      // (인박스 현품표는 Sheet 3 및 인박스 사양 섹션에서 확인)

      const popH = Math.max((popHeight || 15) * sc, 0.012);
      const totalHeight = bh + (hasPop ? popH : (useAirCap ? (hasPop ? popH : 0.024) : 0));
      const maxDim = Math.max(bw, bd, totalHeight);
      const defaultDist = Math.max(maxDim * 1.6, 1.3);
      const defaultLookY = totalHeight * 0.50;
      const defaultPhi = 0.95; // 약 35° 아이소메트릭 앙각으로 전면/측면 입체감과 상단 배열을 균형 있게 노출
      const defaultTheta = 0.68;
      if (!s.hasCustomAngle) {
        s.tgtDist = defaultDist;
        s.tgtLookY = defaultLookY;
        s.tgtPhi = defaultPhi;
        s.tgtTheta = defaultTheta;
      }

    } else if (mode === 'outbox') {
      // ── Outbox 3D Mode ──
      const obw = outbox?.w || 300;
      const obd = outbox?.d || 200;
      const obh = outbox?.h || 150;
      const cols = arrangement.cols || 1;
      const rows = arrangement.rows || 1;
      const layers = arrangement.layers || 1;

      const sc = Math.min(0.020, 5.5 / Math.max(obw, obd));
      const bw = obw * sc, bd = obd * sc, bh = obh * sc;

      // Outer Box (Clean Blue Frame)
      const oGeo = new THREE.BoxGeometry(bw, bh, bd);
      const oMat = new THREE.MeshStandardMaterial({
        color: 0x2563EB,
        transparent: true,
        opacity: 0.08,
        roughness: 0.35,
        metalness: 0.15,
        depthWrite: false
      });
      const oMesh = new THREE.Mesh(oGeo, oMat);
      oMesh.position.set(0, bh / 2, 0);
      s.scene.add(oMesh);
      oMesh.add(new THREE.LineSegments(
        new THREE.EdgesGeometry(oGeo, 5),
        new THREE.LineBasicMaterial({ color: 0x3B82F6, transparent: true, opacity: 0.95 })
      ));

      const vGapW = Math.min(26 * sc, bw * 0.18);
      const vGapD = Math.min(26 * sc, bd * 0.18);
      const vGapH = Math.min(26 * sc, bh * 0.18);
      const cellW = (bw - vGapW) / cols;
      const cellD = (bd - vGapD) / rows;
      const cellH = (bh - vGapH) / layers;
      const px0 = -bw / 2 + vGapW / 2;
      const pz0 = -bd / 2 + vGapD / 2;
      const py0 = vGapH / 2;

      if (useInbox) {
        // ── Case A: Outbox containing distinct solid Inboxes (인박스 실물 골판지 박스 형태 렌더링) ──
        let inboxIndex = 1;
        const totalInboxes = cols * rows * layers;
        const ibMat = labelInfo?.isZipperBag
          ? makeLabelMaterial(createZipperBagLabelTexture(labelInfo), labelInfo?.zipperBagLabelImage)
          : makeLabelMaterial(createInboxLabelTexture(labelInfo), labelInfo?.inboxLabelImage);

        for (let lz = 0; lz < layers; lz++) {
          for (let ry = 0; ry < rows; ry++) {
            for (let cx = 0; cx < cols; cx++) {
              const ibX = px0 + cx * cellW;
              const ibY = py0 + lz * cellH;
              const ibZ = pz0 + ry * cellD;
              const gapIb = 0.014;
              const ibW = cellW - gapIb;
              const ibH = cellH - gapIb * 0.5;
              const ibD = cellD - gapIb;

              // 1. Solid Kraft Corrugated Inbox Box Body (실물 골판지 인박스 형태)
              const ibColor = (cx + ry + lz) % 2 === 0 ? 0xE6AA68 : 0xD4924A;
              const ibMesh = makeBox(s.scene, ibW, ibD, ibH, ibColor, ibX, ibY, ibZ, 0.65, 0.02, 0.95);

              // 2. Center Top Sealing Tape Line (골판지 박스 상단 중앙 테이핑)
              const tapeW = ibW * 0.96;
              const tapeD = Math.min(ibD * 0.16, 0.024);
              const tapeH = 0.002;
              const tapeGeo = new THREE.BoxGeometry(tapeW, tapeH, tapeD);
              const tapeMat = new THREE.MeshStandardMaterial({ color: 0xB45309, roughness: 0.25, metalness: 0.1 });
              const tapeMesh = new THREE.Mesh(tapeGeo, tapeMat);
              tapeMesh.position.set(ibX + ibW / 2, ibY + ibH + tapeH / 2, ibZ + ibD / 2);
              s.scene.add(tapeMesh);

              // 3. Inbox Shipping Label on Front (+Z face) of each Inbox (현품표 부착)
              if (localShowShippingLabel && ibMat) {
                const lblW = ibW * 0.54;
                const lblH = ibH * 0.46;
                const lblGeo = new THREE.PlaneGeometry(lblW, lblH);
                const lblMesh = new THREE.Mesh(lblGeo, ibMat);
                lblMesh.position.set(ibX + ibW * 0.68, ibY + ibH * 0.50, ibZ + ibD + 0.003);
                s.scene.add(lblMesh);
              }

              // 4. White Clean Grid/Edge Outline on each inbox for crisp contrast
              const ibEdgeGeo = new THREE.EdgesGeometry(new THREE.BoxGeometry(ibW, ibH, ibD), 12);
              const ibEdgeMat = new THREE.LineBasicMaterial({ color: 0xFFFFFF, transparent: true, opacity: 0.90 });
              ibMesh.add(new THREE.LineSegments(ibEdgeGeo, ibEdgeMat));

              // 5. Distinct Number Badge on Inbox (NO.1, NO.2 ...)
              const badgeCanvas = document.createElement('canvas');
              badgeCanvas.width = 128;
              badgeCanvas.height = 64;
              const bCtx = badgeCanvas.getContext('2d');
              bCtx.fillStyle = '#7C3AED'; // Vivid Purple Badge
              bCtx.fillRect(0, 0, 128, 64);
              bCtx.fillStyle = '#FFFFFF';
              bCtx.font = 'bold 32px sans-serif';
              bCtx.textAlign = 'center';
              bCtx.textBaseline = 'middle';
              bCtx.fillText(`IN-${inboxIndex}`, 64, 32);
              const bTex = new THREE.CanvasTexture(badgeCanvas);
              const bMat = new THREE.MeshBasicMaterial({ map: bTex, transparent: true });
              const bGeo = new THREE.PlaneGeometry(ibW * 0.30, ibH * 0.20);
              const bMesh = new THREE.Mesh(bGeo, bMat);
              bMesh.position.set(ibX + ibW * 0.22, ibY + ibH * 0.68, ibZ + ibD + 0.004);
              s.scene.add(bMesh);

              inboxIndex++;
            }
          }
        }

        // Air Cap Cushion: 인박스 적재 상단 빈 공간 완충재 투입 (사진 실물과 100% 동일)
        if (useAirCap) {
          const padW = bw - vGapW;
          const padD = bd - vGapD;
          const padH = 0.028;
          const padY = py0 + layers * cellH;
          makeAirCapBuffer(s.scene, padW, padD, padH, px0, padY, pz0, false, cols, rows);
        }

      } else {
        // ── Case B: Direct Unit Box Packing into Outbox (단상자 아웃박스 직접 수납) ──
        for (let lz = 0; lz < layers; lz++) {
          for (let ry = 0; ry < rows; ry++) {
            for (let cx = 0; cx < cols; cx++) {
              const [colA, colB] = brightKraftPalette[lz % brightKraftPalette.length];
              const col = (cx + ry) % 2 === 0 ? colA : colB;
              const gap3d = 0.01;
              makeUnitBoxWithPop(
                s.scene,
                cellW - gap3d, cellD - gap3d, cellH - gap3d * 0.5,
                col,
                px0 + cx * cellW, py0 + lz * cellH, pz0 + ry * cellD,
                ry,
                rows,
                hasPop,
                popHeight,
                sc
              );
            }
          }
        }

        // Air Cap Cushion: 단상자 cols x rows 격자와 1:1로 일치하는 개별 에어쿠션 완충재 충진
        if (useAirCap) {
          const popH = Math.max((popHeight || 15) * sc, 0.012);
          const padW = bw - vGapW;
          const padD = bd - vGapD;
          const padH = hasPop ? popH : 0.024;
          const padY = py0 + layers * cellH;
          makeAirCapBuffer(s.scene, padW, padD, padH, px0, padY, pz0, hasPop, cols, rows);
        }
      }

      // [Batch 3/3] 아웃박스 외관 단측면(짧은 면) 전용 현품표 & 채널스티커 부착 (비겹침 분리 배치)
      const outboxMat = localShowShippingLabel ? makeLabelMaterial(createOutboxLabelTexture(labelInfo), labelInfo?.outboxLabelImage) : null;
      const outboxStickerMat = localShowChannelSticker ? makeLabelMaterial(createChannelStickerTexture(labelInfo), labelInfo?.channelStickerImage) : null;
      const isZShort = bw < bd;
      const shortSpan = isZShort ? bw : bd;
      const hasBothOutboxLabels = Boolean(localShowShippingLabel && outboxMat && localShowChannelSticker && outboxStickerMat);

      if (localShowShippingLabel && outboxMat) {
        const lblW = shortSpan * (hasBothOutboxLabels ? 0.38 : 0.42);
        const lblH = bh * 0.36;
        const offsetAlongShort = hasBothOutboxLabels ? -shortSpan * 0.24 : 0;
        const lMesh = new THREE.Mesh(new THREE.PlaneGeometry(lblW, lblH), outboxMat);
        if (isZShort) {
          lMesh.position.set(offsetAlongShort, bh * 0.58, bd / 2 + 0.003);
        } else {
          lMesh.position.set(bw / 2 + 0.003, bh * 0.58, -offsetAlongShort);
          lMesh.rotation.set(0, Math.PI / 2, 0);
        }
        s.scene.add(lMesh);
      }

      if (localShowChannelSticker && outboxStickerMat) {
        const stkW = shortSpan * (hasBothOutboxLabels ? 0.34 : 0.38);
        const stkH = bh * 0.34;
        const offsetAlongShort = hasBothOutboxLabels ? shortSpan * 0.24 : 0;
        const sMesh = new THREE.Mesh(new THREE.PlaneGeometry(stkW, stkH), outboxStickerMat);
        if (isZShort) {
          sMesh.position.set(offsetAlongShort, bh * 0.58, bd / 2 + 0.0035);
        } else {
          sMesh.position.set(bw / 2 + 0.0035, bh * 0.58, -offsetAlongShort);
          sMesh.rotation.set(0, Math.PI / 2, 0);
        }
        s.scene.add(sMesh);
      }

      const popH = Math.max((popHeight || 15) * sc, 0.012);
      const totalHeight = bh + (hasPop ? popH : (useAirCap ? 0.024 : 0));
      const maxDim = Math.max(bw, bd, totalHeight);
      const defaultDist = Math.max(maxDim * 1.6, 1.3);
      const defaultLookY = totalHeight * 0.50;
      const defaultPhi = 0.95; // 약 35° 아이소메트릭 앙각으로 전면/측면 입체감과 상단 배열을 균형 있게 노출
      const defaultTheta = 0.68;
      if (!s.hasCustomAngle) {
        s.tgtDist = defaultDist;
        s.tgtLookY = defaultLookY;
        s.tgtPhi = defaultPhi;
        s.tgtTheta = defaultTheta;
      }

    } else {
      // ── Pallet 3D Mode (pallet-cross / pallet-normal / pallet-wrapped) ──
      const isWrapped = mode === 'pallet-wrapped' || mode === 'pallet_wrapped';
      const isCross = mode === 'pallet-cross' || (isWrapped && palletConfig?.mode !== 'pallet-normal');
      const pw = palletConfig?.w || 1100;
      const pd = palletConfig?.d || 1100;
      const stacks = Math.min(palletConfig?.stacks || 8, 20);
      const sc = 0.004;

      const baseY = makePalletMesh(s.scene, pw, pd, sc, 0);
      const obh = (outbox?.h || 150) * sc;

      // Positions from pattern
      const tierPositions = getPalletPatternPositions(palletConfig?.pattern, pw, pd, sc);

      // Determine outer bounds of pallet tier
      let boundMinX = Infinity, boundMaxX = -Infinity;
      let boundMinZ = Infinity, boundMaxZ = -Infinity;

      tierPositions.forEach((box) => {
        boundMinX = Math.min(boundMinX, box.x);
        boundMaxX = Math.max(boundMaxX, box.x + box.w);
        boundMinZ = Math.min(boundMinZ, box.z);
        boundMaxZ = Math.max(boundMaxZ, box.z + box.d);

        if (isCross) {
          const interlocked = getInterlockedBox(box.x, box.z, box.w, box.d, palletConfig?.pattern?.category, pw * sc, pd * sc);
          boundMinX = Math.min(boundMinX, interlocked.x);
          boundMaxX = Math.max(boundMaxX, interlocked.x + interlocked.w);
          boundMinZ = Math.min(boundMinZ, interlocked.z);
          boundMaxZ = Math.max(boundMaxZ, interlocked.z + interlocked.d);
        }
      });

      if (!isFinite(boundMinX)) {
        boundMinX = -pw * sc / 2;
        boundMaxX = pw * sc / 2;
        boundMinZ = -pd * sc / 2;
        boundMaxZ = pd * sc / 2;
      }

      const outboxMat = localShowShippingLabel ? makeLabelMaterial(createOutboxLabelTexture(labelInfo), labelInfo?.outboxLabelImage) : null;
      const stickerMat = localShowChannelSticker ? makeLabelMaterial(createChannelStickerTexture(labelInfo), labelInfo?.channelStickerImage) : null;

      for (let layer = 0; layer < stacks; layer++) {
        const layerY = baseY + layer * obh;
        const [colA, colB] = brightKraftPalette[layer % brightKraftPalette.length];
        const isOddLayer = layer % 2 === 1;

        tierPositions.forEach((box, bIdx) => {
          let bx = box.x;
          let bz = box.z;
          let bw = box.w;
          let bd = box.d;

          if (isCross && isOddLayer) {
            // 홀수단 교차 적재 (Interlocking Stacking: 핀휠은 좌우반전, 격자는 90도 회전)
            const interlocked = getInterlockedBox(bx, bz, bw, bd, palletConfig?.pattern?.category, pw * sc, pd * sc);
            bx = interlocked.x;
            bz = interlocked.z;
            bw = interlocked.w;
            bd = interlocked.d;
          }

          const col = (bIdx + layer) % 2 === 0 ? colA : colB;
          const boxMesh = makeBox(s.scene, bw - 0.006, bd - 0.006, obh - 0.003, col, bx, layerY, bz, 0.60, 0.02, 0.98);

          // Top tape line on outboxes
          const tapeW = bw * 0.95;
          const tapeD = Math.min(bd * 0.15, 0.025);
          const tapeGeo = new THREE.BoxGeometry(tapeW, 0.002, tapeD);
          const tapeMat = new THREE.MeshStandardMaterial({ color: 0x92400E, roughness: 0.3 });
          const tapeMesh = new THREE.Mesh(tapeGeo, tapeMat);
          tapeMesh.position.set(bx + bw / 2, layerY + obh + 0.001, bz + bd / 2);
          s.scene.add(tapeMesh);

          // ── 아웃박스 외벽 라벨: 팔레트 적재(pallet-cross/normal) 및 랩핑(pallet-wrapped) 공통 부착 ──
          const lblW = bw * 0.38;
          const lblH = obh * 0.36;
          const stkW = bw * 0.32;
          const stkH = obh * 0.32;

          const isZShort = bw < bd;
          const isXShort = bd <= bw;
          const bothShort = localShowShippingLabel && outboxMat && localShowChannelSticker && stickerMat;
          const zLblW = bothShort ? bw * 0.28 : bw * 0.36;
          const zStkW = bothShort ? bw * 0.26 : bw * 0.34;
          const xLblW = bothShort ? bd * 0.28 : bd * 0.36;
          const xStkW = bothShort ? bd * 0.26 : bd * 0.34;

          // 1. Front (+Z face) — 각대 폭 안쪽 단측면 중앙 배치
          if (Math.abs((bz + bd) - boundMaxZ) < 0.02) {
            if (isZShort && localShowShippingLabel && outboxMat) {
              const lMesh = new THREE.Mesh(new THREE.PlaneGeometry(zLblW, lblH), outboxMat);
              lMesh.position.set(bx + bw * (bothShort ? 0.35 : 0.50), layerY + obh * 0.62, bz + bd + 0.003);
              s.scene.add(lMesh);
            }
            if (isZShort && localShowChannelSticker && stickerMat) {
              const sMesh = new THREE.Mesh(new THREE.PlaneGeometry(zStkW, stkH), stickerMat);
              sMesh.position.set(bx + bw * (bothShort ? 0.65 : 0.50), layerY + obh * 0.62, bz + bd + 0.0035);
              s.scene.add(sMesh);
            }
          }

          // 2. Right (+X face) — 각대 폭 안쪽 단측면 중앙 배치
          if (Math.abs((bx + bw) - boundMaxX) < 0.02) {
            if (isXShort && localShowShippingLabel && outboxMat) {
              const lMesh = new THREE.Mesh(new THREE.PlaneGeometry(xLblW, lblH), outboxMat);
              lMesh.position.set(bx + bw + 0.003, layerY + obh * 0.62, bz + bd * (bothShort ? 0.65 : 0.50));
              lMesh.rotation.set(0, Math.PI / 2, 0);
              s.scene.add(lMesh);
            }
            if (isXShort && localShowChannelSticker && stickerMat) {
              const sMesh = new THREE.Mesh(new THREE.PlaneGeometry(xStkW, stkH), stickerMat);
              sMesh.position.set(bx + bw + 0.0035, layerY + obh * 0.62, bz + bd * (bothShort ? 0.35 : 0.50));
              sMesh.rotation.set(0, Math.PI / 2, 0);
              s.scene.add(sMesh);
            }
          }

          // 3. Left (-X face) — 각대 폭 안쪽 단측면 중앙 배치
          if (Math.abs(bx - boundMinX) < 0.02) {
            if (isXShort && localShowShippingLabel && outboxMat) {
              const lMesh = new THREE.Mesh(new THREE.PlaneGeometry(xLblW, lblH), outboxMat);
              lMesh.position.set(bx - 0.003, layerY + obh * 0.62, bz + bd * (bothShort ? 0.35 : 0.50));
              lMesh.rotation.set(0, -Math.PI / 2, 0);
              s.scene.add(lMesh);
            }
            if (isXShort && localShowChannelSticker && stickerMat) {
              const sMesh = new THREE.Mesh(new THREE.PlaneGeometry(xStkW, stkH), stickerMat);
              sMesh.position.set(bx - 0.0035, layerY + obh * 0.62, bz + bd * (bothShort ? 0.65 : 0.50));
              sMesh.rotation.set(0, -Math.PI / 2, 0);
              s.scene.add(sMesh);
            }
          }

          // 4. Back (-Z face) — 각대 폭 안쪽 단측면 중앙 배치
          if (Math.abs(bz - boundMinZ) < 0.02) {
            if (isZShort && localShowShippingLabel && outboxMat) {
              const lMesh = new THREE.Mesh(new THREE.PlaneGeometry(zLblW, lblH), outboxMat);
              lMesh.position.set(bx + bw * (bothShort ? 0.65 : 0.50), layerY + obh * 0.62, bz - 0.003);
              lMesh.rotation.set(0, Math.PI, 0);
              s.scene.add(lMesh);
            }
            if (isZShort && localShowChannelSticker && stickerMat) {
              const sMesh = new THREE.Mesh(new THREE.PlaneGeometry(zStkW, stkH), stickerMat);
              sMesh.position.set(bx + bw * (bothShort ? 0.35 : 0.50), layerY + obh * 0.62, bz - 0.0035);
              sMesh.rotation.set(0, Math.PI, 0);
              s.scene.add(sMesh);
            }
          }
        });
      }

      // 팔레트 적재 보호 패드 생성 함수 (하단 골판지 슬립 패드 + 상단 보호 탑패드)
      const makePalletPads = (scene, minX, maxX, minZ, maxZ, baseY, totalHeight, sc) => {
        const padThickness = 0.008; // 약 4~5mm 골판지 두께감
        const padMargin = 0.012; // 박스타워 외곽으로 1~2cm 돌출된 실제 패드 마진
        const padW = (maxX - minX) + padMargin * 2;
        const padD = (maxZ - minZ) + padMargin * 2;
        const centerX = (minX + maxX) / 2;
        const centerZ = (minZ + maxZ) / 2;

        const padGeo = new THREE.BoxGeometry(padW, padThickness, padD);
        const padMat = new THREE.MeshStandardMaterial({
          color: 0xc49a6c, // 골판지 크라프트 황갈색
          roughness: 0.88,
          metalness: 0.05
        });
        const edgesGeo = new THREE.EdgesGeometry(padGeo);
        const edgesMat = new THREE.LineBasicMaterial({ color: 0x8a6036, linewidth: 1.5 });

        // 1. 하단 보호 패드 (팔레트 목재 상판과 1단 박스 사이 — 최상단 덮개 패드는 박스 경계선 시인성을 위해 제거)
        const bottomPad = new THREE.Mesh(padGeo, padMat);
        bottomPad.position.set(centerX, baseY - padThickness / 2 - 0.001, centerZ);
        bottomPad.castShadow = true;
        bottomPad.receiveShadow = true;
        const bottomLines = new THREE.LineSegments(edgesGeo, edgesMat);
        bottomPad.add(bottomLines);
        scene.add(bottomPad);
      };

      // 팔레트 적재 완성품 스트레치 필름 랩핑 렌더링 함수 (반투명 포장 비닐 + 텐션 밴드 레이어 라인)
      const makePalletStretchFilmWrap = (scene, minX, maxX, minZ, maxZ, baseY, totalHeight) => {
        const wrapMargin = 0.010; // 박스타워 및 각대 외곽으로 약 1.5cm 여유 마진
        const wrapW = (maxX - minX) + wrapMargin * 2;
        const wrapD = (maxZ - minZ) + wrapMargin * 2;
        const wrapH = totalHeight + 0.008;
        const centerX = (minX + maxX) / 2;
        const centerZ = (minZ + maxZ) / 2;
        const centerY = baseY + totalHeight / 2;

        // 1. 투명 스트레치 필름 슬리브 (고광택 + 부드러운 반투명 플라스틱 재질)
        const wrapGeo = new THREE.BoxGeometry(wrapW, wrapH, wrapD);
        const wrapMat = new THREE.MeshStandardMaterial({
          color: 0xE0F2FE, // 은은한 스카이블루 투명 비닐 틴트
          transparent: true,
          opacity: 0.35,
          roughness: 0.10,
          metalness: 0.18,
          depthWrite: false
        });
        const wrapMesh = new THREE.Mesh(wrapGeo, wrapMat);
        wrapMesh.position.set(centerX, centerY, centerZ);
        scene.add(wrapMesh);

        // 2. 외곽 하이라이트 모서리선
        const edgeGeo = new THREE.EdgesGeometry(wrapGeo, 15);
        const edgeMat = new THREE.LineBasicMaterial({
          color: 0x93C5FD,
          transparent: true,
          opacity: 0.75
        });
        wrapMesh.add(new THREE.LineSegments(edgeGeo, edgeMat));

        // 3. 물류 랩핑 턴(Turn) 텐션 밴드 라인 (실제 팔레트 랩핑기 회전 밴딩 효과)
        const bandCount = Math.max(5, Math.min(10, Math.round(totalHeight / 0.12)));
        for (let b = 1; b < bandCount; b++) {
          const bandY = baseY + (totalHeight * (b / bandCount));
          const bandGeo = new THREE.BufferGeometry();
          const halfW = wrapW / 2 + 0.001;
          const halfD = wrapD / 2 + 0.001;
          const points = [
            new THREE.Vector3(centerX - halfW, bandY, centerZ - halfD),
            new THREE.Vector3(centerX + halfW, bandY, centerZ - halfD),
            new THREE.Vector3(centerX + halfW, bandY, centerZ + halfD),
            new THREE.Vector3(centerX - halfW, bandY, centerZ + halfD),
            new THREE.Vector3(centerX - halfW, bandY, centerZ - halfD)
          ];
          bandGeo.setFromPoints(points);
          const bandMat = new THREE.LineBasicMaterial({
            color: 0x38BDF8,
            transparent: true,
            opacity: b % 2 === 0 ? 0.70 : 0.45
          });
          const bandLine = new THREE.Line(bandGeo, bandMat);
          scene.add(bandLine);
        }
      };

      // Pallet Pads & Corner Posts (사용자 선택 유무에 따라 각대 노출/미노출)
      if (localUseCornerPost || usePad) {
        let boundMinX = Infinity, boundMaxX = -Infinity;
        let boundMinZ = Infinity, boundMaxZ = -Infinity;

        tierPositions.forEach((box) => {
          boundMinX = Math.min(boundMinX, box.x);
          boundMaxX = Math.max(boundMaxX, box.x + box.w);
          boundMinZ = Math.min(boundMinZ, box.z);
          boundMaxZ = Math.max(boundMaxZ, box.z + box.d);

          if (isCross) {
            const interlocked = getInterlockedBox(box.x, box.z, box.w, box.d, palletConfig?.pattern?.category, pw * sc, pd * sc);
            boundMinX = Math.min(boundMinX, interlocked.x);
            boundMaxX = Math.max(boundMaxX, interlocked.x + interlocked.w);
            boundMinZ = Math.min(boundMinZ, interlocked.z);
            boundMaxZ = Math.max(boundMaxZ, interlocked.z + interlocked.d);
          }
        });

        if (!isFinite(boundMinX)) {
          boundMinX = -pw * sc / 2;
          boundMaxX = pw * sc / 2;
          boundMinZ = -pd * sc / 2;
          boundMaxZ = pd * sc / 2;
        }

        const totalHeight = stacks * obh;
        if (usePad || localUseCornerPost) {
          makePalletPads(s.scene, boundMinX, boundMaxX, boundMinZ, boundMaxZ, baseY, totalHeight, sc);
        }
        if (localUseCornerPost) {
          makeCornerPostsAndStraps(s.scene, boundMinX, boundMaxX, boundMinZ, boundMaxZ, totalHeight, baseY, sc);
        }
      }

      // ── [신규 항목] 팔레트 랩핑 및 현품표 부착 도면 (mode === 'pallet-wrapped') ──
      if (isWrapped) {
        const totalHeight = stacks * obh;
        makePalletStretchFilmWrap(s.scene, boundMinX, boundMaxX, boundMinZ, boundMaxZ, baseY, totalHeight);

        // Pallet Shipping Tag (팔레트 현품표: 스트레치 필름 랩핑 전면에 부착)
        if (localShowShippingLabel) {
          const palletMat = makeLabelMaterial(createPalletLabelTexture(labelInfo), labelInfo?.palletLabelImage);
          const pltW = (boundMaxX - boundMinX) * 0.28;
          const pltH = obh * 1.55;
          const palletLabelY = baseY + Math.min(stacks * 0.52, Math.max(stacks - 1.2, 1)) * obh;
          const pltMesh = new THREE.Mesh(new THREE.PlaneGeometry(pltW, pltH), palletMat);
          // 랩핑 필름 외곽(+Z)에 정밀 배치 (wrapMargin: 0.010 + 0.005 = 0.015)
          pltMesh.position.set((boundMinX + boundMaxX) / 2, palletLabelY, boundMaxZ + 0.016);
          s.scene.add(pltMesh);
        }
      }

      const totalH = baseY + stacks * obh;
      const maxDim = Math.max(pw * sc, pd * sc, totalH);
      const defaultDist = Math.max(maxDim * 2.2, 3.2);
      const defaultLookY = totalH * 0.50;
      const defaultPhi = 0.98;
      const defaultTheta = 0.65;
      if (!s.hasCustomAngle) {
        s.tgtDist = defaultDist;
        s.tgtLookY = defaultLookY;
        s.tgtPhi = defaultPhi;
        s.tgtTheta = defaultTheta;
      }
    }
  }, [mode, inbox, outbox, unitBox, arrangement, palletConfig, useInbox, hasPop, popHeight, useAirCap, localUseCornerPost, usePad, labelInfo, localShowShippingLabel, localShowChannelSticker]);

  // ── WebGL 렌더 루프 및 일시정지 제어 (저장/다운로드 중 메인 스레드 블로킹 방지) ──
  useEffect(() => {
    isPausedRef.current = isPaused;
    const s = stateRef.current;
    if (isPaused) {
      // 일시정지 시 예약된 애니메이션 프레임을 즉시 취소
      if (s.animFrame) {
        cancelAnimationFrame(s.animFrame);
        s.animFrame = null;
      }
    } else {
      // 재개 시 렌더러/씬/카메라가 준비되어 있으면 루프 재시작
      if (!s.animFrame && s.renderer && s.scene && s.camera) {
        s.animFrame = requestAnimationFrame(renderLoop);
      }
    }
  }, [isPaused]);

  // 60fps 구면좌표 보간(lerp) 및 WebGL 프레임 렌더링 루프
  const renderLoop = useCallback(() => {
    const s = stateRef.current;
    if (!s.renderer || !s.scene || !s.camera) return;

    if (isPausedRef.current) {
      s.animFrame = null;
      return;
    }

    // 1. 목표 카메라 각도/거리로 부드럽게 보간(lerp 0.15)
    s.theta += (s.tgtTheta - s.theta) * 0.15;
    s.phi += (s.tgtPhi - s.phi) * 0.15;
    s.dist += (s.tgtDist - s.dist) * 0.15;
    s.lookY += (s.tgtLookY - s.lookY) * 0.15;

    // 2. 구면좌표(dist, phi, theta) -> 직교좌표(x, y, z) 변환 후 바닥 관통 방지(y >= 0.08)
    const x = s.dist * Math.sin(s.phi) * Math.cos(s.theta);
    const y = s.dist * Math.cos(s.phi);
    const z = s.dist * Math.sin(s.phi) * Math.sin(s.theta);

    s.camera.position.set(x, Math.max(y, 0.08), z);
    s.camera.lookAt(0, s.lookY, 0);

    // 3. WebGL 프레임 드로우 및 다음 rAF 예약
    s.renderer.render(s.scene, s.camera);

    // Schedule next frame for continuous interactive 3D navigation
    s.animFrame = requestAnimationFrame(renderLoop);
  }, []);

  // ── Smart Auto-Crop for 3D Snapshot ──
  const cropCanvasContent = (sourceCanvas) => {
    if (!sourceCanvas) return null;
    try {
      const w = sourceCanvas.width;
      const h = sourceCanvas.height;
      if (!w || !h) return sourceCanvas.toDataURL('image/png');

      // Create a 2D canvas to inspect rendered pixels
      const tempCanvas = document.createElement('canvas');
      tempCanvas.width = w;
      tempCanvas.height = h;
      const tempCtx = tempCanvas.getContext('2d');
      tempCtx.drawImage(sourceCanvas, 0, 0);

      const imgData = tempCtx.getImageData(0, 0, w, h);
      const data = imgData.data;

      let minX = w, maxX = 0, minY = h, maxY = 0;
      let found = false;

      for (let y = 0; y < h; y++) {
        for (let x = 0; x < w; x++) {
          const idx = (y * w + x) * 4;
          const r = data[idx];
          const g = data[idx + 1];
          const b = data[idx + 2];
          const a = data[idx + 3];

          // Pure white (255,255,255) or near-white / transparent background
          const isBg = a < 20 || (r >= 240 && g >= 240 && b >= 240);
          if (!isBg) {
            found = true;
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
          }
        }
      }

      if (!found || (maxX - minX < 20) || (maxY - minY < 20)) {
        return sourceCanvas.toDataURL('image/png');
      }

      // 8% proportional padding around model bounding box + 12px safe margin to prevent top clipping
      const padX = Math.round((maxX - minX) * 0.08) + 12;
      const padY = Math.round((maxY - minY) * 0.08) + 12;

      const actualMinX = Math.max(0, minX - padX);
      const actualMaxX = Math.min(w - 1, maxX + padX);
      const actualMinY = Math.max(0, minY - padY);
      const actualMaxY = Math.min(h - 1, maxY + padY);

      const cropX = actualMinX;
      const cropY = actualMinY;
      const cropW = actualMaxX - actualMinX + 1;
      const cropH = actualMaxY - actualMinY + 1;

      const croppedCanvas = document.createElement('canvas');
      croppedCanvas.width = cropW;
      croppedCanvas.height = cropH;
      const cCtx = croppedCanvas.getContext('2d');
      cCtx.drawImage(tempCanvas, cropX, cropY, cropW, cropH, 0, 0, cropW, cropH);

      return croppedCanvas.toDataURL('image/png');
    } catch (e) {
      console.warn('Auto-crop fallback to original canvas dataUrl', e);
      return sourceCanvas.toDataURL('image/png');
    }
  };

  // ── Canvas Snapshot with Ground/Grid Temporarily Hidden & High-DPI Support ──
  const performSnapshotCapture = (targetScale = 1.5) => {
    const canvas = canvasRef.current;
    if (!canvas) return null;
    setIsCapturing(true);
    const s = stateRef.current;
    let dataUrl = null;
    if (s.renderer && s.scene && s.camera) {
      const prevGroundVis = s.ground ? s.ground.visible : true;
      const prevGridVis = s.grid ? s.grid.visible : true;
      if (s.ground) s.ground.visible = false;
      if (s.grid) s.grid.visible = false;

      // [고화질 렌더링] 엑셀/PDF 인쇄 시 뭉개짐 방지를 위해 일시적으로 픽셀 해상도 1.5~2.0배 확장
      const originalRatio = s.renderer.getPixelRatio ? s.renderer.getPixelRatio() : 1;
      const enhancedRatio = Math.min((window.devicePixelRatio || 1) * targetScale, 3.0);
      try {
        if (s.renderer.setPixelRatio && enhancedRatio > originalRatio) {
          s.renderer.setPixelRatio(enhancedRatio);
        }
        s.renderer.render(s.scene, s.camera);
        dataUrl = cropCanvasContent(canvas);
      } finally {
        if (s.renderer.setPixelRatio && enhancedRatio > originalRatio) {
          s.renderer.setPixelRatio(originalRatio);
        }
        if (s.ground) s.ground.visible = prevGroundVis;
        if (s.grid) s.grid.visible = prevGridVis;
        s.renderer.render(s.scene, s.camera);
      }

      if (onCapture && dataUrl) {
        onCapture(dataUrl, mode);
      }
    }
    setTimeout(() => setIsCapturing(false), 200);
    return dataUrl;
  };

  const handleCapture = () => {
    performSnapshotCapture(1.5);
  };

  // 📸 고화질 3D PNG 직접 다운로드 핸들러
  const handleDownloadPNG = () => {
    const dataUrl = performSnapshotCapture();
    if (dataUrl) {
      const link = document.createElement('a');
      const now = new Date();
      const timestamp = `${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}_${String(now.getHours()).padStart(2, '0')}${String(now.getMinutes()).padStart(2, '0')}`;
      link.download = `packaging_3d_${mode}_${timestamp}.png`;
      link.href = dataUrl;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
    }
  };

  // ⛶ 3D 뷰어 전체화면(Fullscreen) 토글
  const handleToggleFullscreen = () => {
    if (!containerRef.current) return;
    if (!document.fullscreenElement) {
      containerRef.current.requestFullscreen().then(() => {
        setIsFullscreen(true);
      }).catch(err => console.error("Fullscreen request failed", err));
    } else {
      document.exitFullscreen().then(() => {
        setIsFullscreen(false);
      }).catch(err => console.error("Exit fullscreen failed", err));
    }
  };

  const handleResetView = () => {
    const s = stateRef.current;
    s.hasCustomAngle = false;
    if (mode === 'inbox') {
      const ibw = (inbox?.w || unitBox.w * arrangement.cols + 16) || 120;
      const ibd = (inbox?.d || unitBox.d * arrangement.rows + 16) || 120;
      const ibh = (inbox?.h || unitBox.h * arrangement.layers + 16) || 150;
      const sc = Math.min(0.020, 5.5 / Math.max(ibw, ibd));
      const bw = ibw * sc, bd = ibd * sc, bh = ibh * sc;
      const popH = Math.max((popHeight || 15) * sc, 0.012);
      const totalHeight = bh + (hasPop ? popH : (useAirCap ? (hasPop ? popH : 0.024) : 0));
      const maxDim = Math.max(bw, bd, totalHeight);
      s.tgtDist = Math.max(maxDim * 1.6, 1.3);
      s.tgtLookY = totalHeight * 0.50;
      s.tgtPhi = 0.95;
      s.tgtTheta = 0.68;
    } else if (mode === 'outbox') {
      const obw = outbox?.w || 300;
      const obd = outbox?.d || 200;
      const obh = outbox?.h || 150;
      const sc = Math.min(0.020, 5.5 / Math.max(obw, obd));
      const bw = obw * sc, bd = obd * sc, bh = obh * sc;
      const popH = Math.max((popHeight || 15) * sc, 0.012);
      const totalHeight = bh + (hasPop ? popH : (useAirCap ? 0.024 : 0));
      const maxDim = Math.max(bw, bd, totalHeight);
      s.tgtDist = Math.max(maxDim * 1.6, 1.3);
      s.tgtLookY = totalHeight * 0.50;
      s.tgtPhi = 0.95;
      s.tgtTheta = 0.68;
    } else {
      const pw = palletConfig?.w || 1100;
      const pd = palletConfig?.d || 1100;
      const stacks = Math.min(palletConfig?.stacks || 8, 20);
      const sc = 0.004;
      const obh = (outbox?.h || 150) * sc;
      const baseY = 0.144;
      const totalH = baseY + stacks * obh;
      const maxDim = Math.max(pw * sc, pd * sc, totalH);
      s.tgtDist = Math.max(maxDim * 2.2, 3.2);
      s.tgtLookY = totalH * 0.50;
      s.tgtPhi = 0.98;
      s.tgtTheta = 0.65;
    }
    if (onViewChange) {
      onViewChange(null);
    }
  };

  const handleZoomIn = () => {
    const s = stateRef.current;
    s.tgtDist = Math.max(0.6, s.tgtDist * 0.82);
    s.hasCustomAngle = true;
    if (onViewChange) {
      onViewChange({ theta: s.tgtTheta, phi: s.tgtPhi, dist: s.tgtDist, lookY: s.tgtLookY });
    }
  };

  const handleZoomOut = () => {
    const s = stateRef.current;
    s.tgtDist = Math.min(80, s.tgtDist * 1.25);
    s.hasCustomAngle = true;
    if (onViewChange) {
      onViewChange({ theta: s.tgtTheta, phi: s.tgtPhi, dist: s.tgtDist, lookY: s.tgtLookY });
    }
  };

  const handleRotateLeft = () => {
    const s = stateRef.current;
    s.tgtTheta += Math.PI / 6; // 30도 좌회전
    s.hasCustomAngle = true;
    if (onViewChange) {
      onViewChange({ theta: s.tgtTheta, phi: s.tgtPhi, dist: s.tgtDist, lookY: s.tgtLookY });
    }
  };

  const handleRotateRight = () => {
    const s = stateRef.current;
    s.tgtTheta -= Math.PI / 6; // 30도 우회전
    s.hasCustomAngle = true;
    if (onViewChange) {
      onViewChange({ theta: s.tgtTheta, phi: s.tgtPhi, dist: s.tgtDist, lookY: s.tgtLookY });
    }
  };

  const handlePitchUp = () => {
    const s = stateRef.current;
    s.tgtPhi = Math.max(0.08, s.tgtPhi - 0.15);
    s.hasCustomAngle = true;
    if (onViewChange) {
      onViewChange({ theta: s.tgtTheta, phi: s.tgtPhi, dist: s.tgtDist, lookY: s.tgtLookY });
    }
  };

  const handlePitchDown = () => {
    const s = stateRef.current;
    s.tgtPhi = Math.min(Math.PI / 2, s.tgtPhi + 0.15);
    s.hasCustomAngle = true;
    if (onViewChange) {
      onViewChange({ theta: s.tgtTheta, phi: s.tgtPhi, dist: s.tgtDist, lookY: s.tgtLookY });
    }
  };

  const handleSetPresetView = (preset) => {
    const s = stateRef.current;
    s.hasCustomAngle = true;
    if (preset === 'iso') {
      s.tgtTheta = mode.startsWith('pallet') ? 0.65 : 0.68;
      s.tgtPhi = mode.startsWith('pallet') ? 0.98 : 0.95;
    } else if (preset === 'top') {
      s.tgtTheta = 0;
      s.tgtPhi = 0.08;
    } else if (preset === 'front') {
      s.tgtTheta = Math.PI / 2; // Looking directly at front (+Z) face
      s.tgtPhi = 1.45;
    } else if (preset === 'side') {
      s.tgtTheta = 0; // Looking directly at side (+X) face
      s.tgtPhi = 1.45;
    }
    if (onViewChange) {
      onViewChange({ theta: s.tgtTheta, phi: s.tgtPhi, dist: s.tgtDist, lookY: s.tgtLookY });
    }
  };

  useImperativeHandle(ref, () => ({
    capture: performSnapshotCapture,
    resetView: handleResetView,
    setPresetView: handleSetPresetView,
    handleResize: () => {
      if (containerRef.current && stateRef.current.renderer && stateRef.current.camera) {
        const w = containerRef.current.clientWidth || 480;
        const h = containerRef.current.clientHeight || (typeof height === 'number' ? height : 420);
        stateRef.current.camera.aspect = w / h;
        stateRef.current.camera.updateProjectionMatrix();
        stateRef.current.renderer.setSize(w, h, false);
        if (stateRef.current.scene) {
          stateRef.current.renderer.render(stateRef.current.scene, stateRef.current.camera);
        }
      }
    },
    getViewConfig: () => {
      const s = stateRef.current;
      return {
        theta: s.tgtTheta,
        phi: s.tgtPhi,
        dist: s.tgtDist,
        lookY: s.tgtLookY
      };
    }
  }), [mode, onCapture, inbox, outbox, unitBox, arrangement, palletConfig, onViewChange, labelInfo]);

  // ── Init Three.js ──
  // ── WebGL/Three.js 씬 초기화, 스튜디오 조명·바닥 구성, 입력 이벤트 및 언마운트 리소스 정리 ──
  useEffect(() => {
    const canvas = canvasRef.current;
    const container = containerRef.current;
    if (!canvas || !container) return;

    // 1. 컨테이너 실측 크기 및 디바이스 픽셀비(DPR) 계산
    const W = container.clientWidth || 480;
    const H = (typeof height === 'number' ? height : container.clientHeight) || 420;
    const pr = window.devicePixelRatio || 1;

    canvas.style.width = '100%';
    canvas.style.height = '100%';
    canvas.style.display = 'block';

    // 2. Three.js Scene & 원근 카메라(FOV 42°) 생성
    const scene = new THREE.Scene();
    scene.background = new THREE.Color(0xFFFFFF); // Pure studio white

    const camera = new THREE.PerspectiveCamera(42, W / H, 0.01, 200);

    // 3. WebGLRenderer 생성 (스냅샷 캡처용 preserveDrawingBuffer 활성화, 그림자 및 ACES 톤매핑 설정)
    const renderer = new THREE.WebGLRenderer({
      canvas,
      antialias: true,
      preserveDrawingBuffer: true
    });
    renderer.setPixelRatio(pr);
    renderer.setSize(W, H, false);
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.35; // Bright, crystal-clear studio look

    // 4. 5-Point 스튜디오 조명 배치 (인덱스 0~4, buildScene 시 유지됨)
    const hemi = new THREE.HemisphereLight(0xFFFFFF, 0xE2E8F0, 1.45);
    scene.add(hemi);

    const sun = new THREE.DirectionalLight(0xFFFFFF, 1.65);
    sun.position.set(8, 18, 8);
    sun.castShadow = true;
    sun.shadow.mapSize.width = 1024;
    sun.shadow.mapSize.height = 1024;
    scene.add(sun);

    const fill = new THREE.DirectionalLight(0xFFFBEB, 1.10);
    fill.position.set(-8, 12, -6);
    scene.add(fill);

    const topLight = new THREE.DirectionalLight(0xFFFFFF, 0.80);
    topLight.position.set(0, 20, 0);
    scene.add(topLight);

    const underBounce = new THREE.DirectionalLight(0xF8FAFC, 0.50);
    underBounce.position.set(0, -6, 0);
    scene.add(underBounce);

    // 5. 스튜디오 바닥 평면 및 그리드 헬퍼 추가 (인덱스 5~6, buildScene 시 유지됨)
    const gGeo = new THREE.PlaneGeometry(30, 30);
    const ground = new THREE.Mesh(gGeo, new THREE.MeshStandardMaterial({ color: 0xF8FAFC, roughness: 1, metalness: 0 }));
    ground.rotation.x = -Math.PI / 2;
    ground.receiveShadow = true;
    scene.add(ground);

    const grid = new THREE.GridHelper(20, 40, 0xCBD5E1, 0xF1F5F9);
    grid.position.y = 0.001;
    scene.add(grid);

    stateRef.current.scene = scene;
    stateRef.current.camera = camera;
    stateRef.current.renderer = renderer;
    stateRef.current.ground = ground;
    stateRef.current.grid = grid;

    // 6. 초기 3D 포장 씬 빌드 및 렌더 루프 시작
    buildScene();
    renderLoop();

    // Mouse & Touch Controls
    const onMouseDown = (e) => {
      stateRef.current.isDragging = true;
      stateRef.current.lx = e.clientX;
      stateRef.current.ly = e.clientY;
      canvas.style.cursor = 'grabbing';
    };

    const onMouseUp = () => {
      stateRef.current.isDragging = false;
      canvas.style.cursor = 'grab';
    };

    const onMouseMove = (e) => {
      if (!stateRef.current.isDragging) return;
      const dx = (e.clientX - stateRef.current.lx) * 0.008;
      const dy = (e.clientY - stateRef.current.ly) * 0.008;
      stateRef.current.tgtTheta -= dx;
      stateRef.current.tgtPhi = Math.max(0.05, Math.min(Math.PI / 2, stateRef.current.tgtPhi + dy));
      stateRef.current.lx = e.clientX;
      stateRef.current.ly = e.clientY;
      stateRef.current.hasCustomAngle = true;
      if (onViewChange) {
        onViewChange({
          theta: stateRef.current.tgtTheta,
          phi: stateRef.current.tgtPhi,
          dist: stateRef.current.tgtDist,
          lookY: stateRef.current.tgtLookY
        });
      }
    };

    const onWheel = (e) => {
      e.preventDefault();
      stateRef.current.tgtDist = Math.max(0.4, Math.min(80, stateRef.current.tgtDist + e.deltaY * 0.004));
      stateRef.current.hasCustomAngle = true;
      if (onViewChange) {
        onViewChange({
          theta: stateRef.current.tgtTheta,
          phi: stateRef.current.tgtPhi,
          dist: stateRef.current.tgtDist,
          lookY: stateRef.current.tgtLookY
        });
      }
    };

    const onTouchStart = (e) => {
      if (e.touches.length === 1) {
        stateRef.current.isDragging = true;
        stateRef.current.lx = e.touches[0].clientX;
        stateRef.current.ly = e.touches[0].clientY;
      } else if (e.touches.length === 2) {
        stateRef.current.touchDist = Math.hypot(
          e.touches[0].clientX - e.touches[1].clientX,
          e.touches[0].clientY - e.touches[1].clientY
        );
      }
    };

    const onTouchMove = (e) => {
      e.preventDefault();
      if (e.touches.length === 1 && stateRef.current.isDragging) {
        const dx = (e.touches[0].clientX - stateRef.current.lx) * 0.008;
        const dy = (e.touches[0].clientY - stateRef.current.ly) * 0.008;
        stateRef.current.tgtTheta -= dx;
        stateRef.current.tgtPhi = Math.max(0.05, Math.min(Math.PI / 2, stateRef.current.tgtPhi + dy));
        stateRef.current.lx = e.touches[0].clientX;
        stateRef.current.ly = e.touches[0].clientY;
        stateRef.current.hasCustomAngle = true;
        if (onViewChange) {
          onViewChange({
            theta: stateRef.current.tgtTheta,
            phi: stateRef.current.tgtPhi,
            dist: stateRef.current.tgtDist,
            lookY: stateRef.current.tgtLookY
          });
        }
      } else if (e.touches.length === 2) {
        const d = Math.hypot(
          e.touches[0].clientX - e.touches[1].clientX,
          e.touches[0].clientY - e.touches[1].clientY
        );
        if (stateRef.current.touchDist) {
          stateRef.current.tgtDist = Math.max(0.4, Math.min(80, stateRef.current.tgtDist - (d - stateRef.current.touchDist) * 0.01));
          stateRef.current.hasCustomAngle = true;
          if (onViewChange) {
            onViewChange({
              theta: stateRef.current.tgtTheta,
              phi: stateRef.current.tgtPhi,
              dist: stateRef.current.tgtDist,
              lookY: stateRef.current.tgtLookY
            });
          }
        }
        stateRef.current.touchDist = d;
      }
    };

    const onTouchEnd = () => {
      stateRef.current.isDragging = false;
      stateRef.current.touchDist = null;
    };

    canvas.addEventListener('mousedown', onMouseDown);
    window.addEventListener('mouseup', onMouseUp);
    canvas.addEventListener('mousemove', onMouseMove);
    canvas.addEventListener('wheel', onWheel, { passive: false });
    canvas.addEventListener('touchstart', onTouchStart, { passive: false });
    canvas.addEventListener('touchmove', onTouchMove, { passive: false });
    canvas.addEventListener('touchend', onTouchEnd);

    // Resize Observer + Fullscreen Exit Sync
    const syncRendererSize = () => {
      if (!container || !stateRef.current.renderer || !stateRef.current.camera) return;
      const width = container.clientWidth;
      const currentHeight = container.clientHeight || (typeof height === 'number' ? height : 420);
      if (width > 0 && currentHeight > 0) {
        stateRef.current.camera.aspect = width / currentHeight;
        stateRef.current.camera.updateProjectionMatrix();
        stateRef.current.renderer.setSize(width, currentHeight, false);
        if (stateRef.current.scene) {
          stateRef.current.renderer.render(stateRef.current.scene, stateRef.current.camera);
        }
      }
    };

    const ro = new ResizeObserver(() => {
      syncRendererSize();
    });
    ro.observe(container);

    const onFullscreenChange = () => {
      const fsActive = Boolean(document.fullscreenElement);
      setIsFullscreen(fsActive);
      requestAnimationFrame(() => {
        requestAnimationFrame(() => {
          syncRendererSize();
        });
      });
    };
    document.addEventListener('fullscreenchange', onFullscreenChange);

    // ── 언마운트 시 WebGL/DOM 리소스 완전 해제 (GPU 메모리 누수 방지) ──
    return () => {
      // 1. 비동기 TextureLoader 콜백이 늦게 도착해도 텍스처를 바인딩하지 않도록 폐기 플래그 설정
      if (stateRef.current) stateRef.current.isDisposed = true;
      // 2. 전체화면·리사이즈 옵저버·애니메이션 루프 및 모든 포인터 이벤트 리스너 해제
      document.removeEventListener('fullscreenchange', onFullscreenChange);
      ro.disconnect();
      cancelAnimationFrame(stateRef.current.animFrame);
      canvas.removeEventListener('mousedown', onMouseDown);
      window.removeEventListener('mouseup', onMouseUp);
      canvas.removeEventListener('mousemove', onMouseMove);
      canvas.removeEventListener('wheel', onWheel);
      canvas.removeEventListener('touchstart', onTouchStart);
      canvas.removeEventListener('touchmove', onTouchMove);
      canvas.removeEventListener('touchend', onTouchEnd);
      // 3. 캐시된 프로시저럴 에어캡 텍스처(컬러맵 + 범프맵) GPU 메모리 해제
      if (airPillowTextureRef.current) {
        airPillowTextureRef.current.dispose();
        airPillowTextureRef.current = null;
      }
      if (airCapBumpTextureRef.current) {
        airCapBumpTextureRef.current.dispose();
        airCapBumpTextureRef.current = null;
      }
      // 4. 씬 내 모든 오브젝트(조명·바닥·박스·라벨 포함)를 제거하며 geometry/material/map 일괄 dispose
      if (stateRef.current.scene) {
        while (stateRef.current.scene.children.length > 0) {
          const child = stateRef.current.scene.children[0];
          stateRef.current.scene.remove(child);
          child.traverse((node) => {
            if (node.geometry) node.geometry.dispose();
            if (node.material) {
              const mats = Array.isArray(node.material) ? node.material : [node.material];
              mats.forEach((m) => {
                if (m && m.map) m.map.dispose();
                if (m) m.dispose();
              });
            }
          });
        }
      }
      // 5. WebGLRenderer 인스턴스 및 WebGL 컨텍스트 리소스 최종 해제
      if (renderer) renderer.dispose();
    };
  }, [height, buildScene, renderLoop]);

  // Re-build scene when props change
  useEffect(() => {
    buildScene();
  }, [buildScene]);

  const containerHeightStyle = typeof height === 'number' ? `${height}px` : (height || '100%');

  useEffect(() => {
    const raf1 = requestAnimationFrame(() => {
      const raf2 = requestAnimationFrame(() => {
        if (containerRef.current && stateRef.current.renderer && stateRef.current.camera) {
          const w = containerRef.current.clientWidth;
          const h = containerRef.current.clientHeight || (typeof height === 'number' ? height : 420);
          if (w > 0 && h > 0) {
            stateRef.current.camera.aspect = w / h;
            stateRef.current.camera.updateProjectionMatrix();
            stateRef.current.renderer.setSize(w, h, false);
            if (stateRef.current.scene) {
              stateRef.current.renderer.render(stateRef.current.scene, stateRef.current.camera);
            }
          }
        }
      });
      return () => cancelAnimationFrame(raf2);
    });
    return () => cancelAnimationFrame(raf1);
  }, [isFullscreen, height]);

  return (
    <div
      ref={containerRef}
      style={{
        position: isFullscreen ? 'fixed' : 'relative',
        inset: isFullscreen ? 0 : undefined,
        zIndex: isFullscreen ? 9999 : undefined,
        width: isFullscreen ? '100vw' : '100%',
        height: isFullscreen ? '100dvh' : containerHeightStyle,
        minHeight: isFullscreen ? '100dvh' : '420px',
        borderRadius: isFullscreen ? 0 : '10px',
        overflow: 'hidden',
        border: '1px solid #E2E8F0',
        background: '#F8FAFC',
        boxShadow: 'inset 0 1px 3px rgba(0,0,0,0.03)',
        ...style
      }}
    >
      <canvas
        ref={canvasRef}
        style={{
          display: 'block',
          width: '100%',
          height: '100%',
          cursor: 'grab'
        }}
      />

      {/* Floating Toolbar */}
      <div
        style={{
          position: 'absolute',
          top: '10px',
          right: '10px',
          display: 'flex',
          gap: '4px',
          zIndex: 10,
          flexWrap: 'wrap',
          justifyContent: 'flex-end'
        }}
      >
        {/* View Angle Presets Group */}
        <div style={{
          display: 'flex',
          gap: '2px',
          background: 'rgba(255, 255, 255, 0.90)',
          backdropFilter: 'blur(4px)',
          padding: '2px 4px',
          borderRadius: '6px',
          border: '1px solid #CBD5E1',
          boxShadow: '0 1px 2px rgba(0,0,0,0.06)'
        }}>
          <button
            type="button"
            onClick={() => handleSetPresetView('iso')}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 6px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="아이소메트릭 입체뷰 (Isometric 3D)"
          >
            입체
          </button>
          <button
            type="button"
            onClick={() => handleSetPresetView('top')}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 6px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="상단 평면도 (Top View)"
          >
            탑뷰
          </button>
          <button
            type="button"
            onClick={() => handleSetPresetView('front')}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 6px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="정면 뷰 (Front View)"
          >
            정면
          </button>
          <button
            type="button"
            onClick={() => handleSetPresetView('side')}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 6px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="측면 뷰 (Side View)"
          >
            측면
          </button>
        </div>

        {/* Label & Sticker Attachment Toggle Groups: 모드별 맞춤 현품표/스티커 토글 */}
        {mode === 'outbox' && useInbox && (
          <div style={{
            display: 'flex',
            alignItems: 'center',
            gap: '3px',
            background: 'rgba(255, 255, 255, 0.92)',
            backdropFilter: 'blur(4px)',
            padding: '2px 5px',
            borderRadius: '6px',
            border: '1px solid #CBD5E1',
            boxShadow: '0 1px 2px rgba(0,0,0,0.06)'
          }}>
            <span style={{ fontSize: '10px', fontWeight: 700, color: '#475569', padding: '0 2px' }}>부착:</span>
            <button
              type="button"
              onClick={handleToggleShippingLabel}
              style={{
                background: localShowShippingLabel ? '#2563EB' : '#F1F5F9',
                border: localShowShippingLabel ? '1px solid #1D4ED8' : '1px solid #CBD5E1',
                borderRadius: '4px',
                padding: '2px 6px',
                fontSize: '11px',
                fontWeight: 700,
                color: localShowShippingLabel ? '#FFFFFF' : '#64748B',
                cursor: 'pointer',
                display: 'flex',
                alignItems: 'center',
                gap: '3px'
              }}
              title="인박스 현품표 부착 여부 실시간 선택"
            >
              <span>📦 인박스 현품표</span>
              <span style={{ fontSize: '9px', opacity: 0.9 }}>{localShowShippingLabel ? 'ON' : 'OFF'}</span>
            </button>
          </div>
        )}

        {(mode === 'pallet-cross' || mode === 'pallet-normal') && (
          <div style={{
            display: 'flex',
            alignItems: 'center',
            gap: '3px',
            background: 'rgba(255, 255, 255, 0.92)',
            backdropFilter: 'blur(4px)',
            padding: '2px 5px',
            borderRadius: '6px',
            border: '1px solid #CBD5E1',
            boxShadow: '0 1px 2px rgba(0,0,0,0.06)'
          }}>
            <span style={{ fontSize: '10px', fontWeight: 700, color: '#475569', padding: '0 2px' }}>부착:</span>
            <button
              type="button"
              onClick={handleToggleShippingLabel}
              style={{
                background: localShowShippingLabel ? '#2563EB' : '#F1F5F9',
                border: localShowShippingLabel ? '1px solid #1D4ED8' : '1px solid #CBD5E1',
                borderRadius: '4px',
                padding: '2px 6px',
                fontSize: '11px',
                fontWeight: 700,
                color: localShowShippingLabel ? '#FFFFFF' : '#64748B',
                cursor: 'pointer',
                display: 'flex',
                alignItems: 'center',
                gap: '3px'
              }}
              title="아웃박스 현품표 부착 여부 실시간 선택"
            >
              <span>📦 아웃박스 현품표</span>
              <span style={{ fontSize: '9px', opacity: 0.9 }}>{localShowShippingLabel ? 'ON' : 'OFF'}</span>
            </button>
            <button
              type="button"
              onClick={handleToggleChannelSticker}
              style={{
                background: localShowChannelSticker ? '#0D9488' : '#F1F5F9',
                border: localShowChannelSticker ? '1px solid #0F766E' : '1px solid #CBD5E1',
                borderRadius: '4px',
                padding: '2px 6px',
                fontSize: '11px',
                fontWeight: 700,
                color: localShowChannelSticker ? '#FFFFFF' : '#64748B',
                cursor: 'pointer',
                display: 'flex',
                alignItems: 'center',
                gap: '3px'
              }}
              title="유통채널 스티커 부착 여부 실시간 선택"
            >
              <span>🏷️ 채널스티커</span>
              <span style={{ fontSize: '9px', opacity: 0.9 }}>{localShowChannelSticker ? 'ON' : 'OFF'}</span>
            </button>
            <button
              type="button"
              onClick={handleToggleCornerPost}
              style={{
                background: localUseCornerPost ? '#D97706' : '#F1F5F9',
                border: localUseCornerPost ? '1px solid #B45309' : '1px solid #CBD5E1',
                borderRadius: '4px',
                padding: '2px 6px',
                fontSize: '11px',
                fontWeight: 700,
                color: localUseCornerPost ? '#FFFFFF' : '#64748B',
                cursor: 'pointer',
                display: 'flex',
                alignItems: 'center',
                gap: '3px'
              }}
              title="팔레트 각대(Corner Post) 적용 여부 실시간 선택"
            >
              <span>📐 각대</span>
              <span style={{ fontSize: '9px', opacity: 0.9 }}>{localUseCornerPost ? 'ON' : 'OFF'}</span>
            </button>
          </div>
        )}

        {(mode === 'pallet-wrapped' || mode === 'pallet_wrapped') && (
          <div style={{
            display: 'flex',
            alignItems: 'center',
            gap: '3px',
            background: 'rgba(255, 255, 255, 0.92)',
            backdropFilter: 'blur(4px)',
            padding: '2px 5px',
            borderRadius: '6px',
            border: '1px solid #CBD5E1',
            boxShadow: '0 1px 2px rgba(0,0,0,0.06)'
          }}>
            <span style={{ fontSize: '10px', fontWeight: 700, color: '#475569', padding: '0 2px' }}>부착:</span>
            <button
              type="button"
              onClick={handleToggleShippingLabel}
              style={{
                background: localShowShippingLabel ? '#2563EB' : '#F1F5F9',
                border: localShowShippingLabel ? '1px solid #1D4ED8' : '1px solid #CBD5E1',
                borderRadius: '4px',
                padding: '2px 6px',
                fontSize: '11px',
                fontWeight: 700,
                color: localShowShippingLabel ? '#FFFFFF' : '#64748B',
                cursor: 'pointer',
                display: 'flex',
                alignItems: 'center',
                gap: '3px'
              }}
              title="팔레트 현품표 부착 여부 실시간 선택"
            >
              <span>📦 팔레트 현품표</span>
              <span style={{ fontSize: '9px', opacity: 0.9 }}>{localShowShippingLabel ? 'ON' : 'OFF'}</span>
            </button>
          </div>
        )}

        {/* Navigation Controls Group */}
        <div style={{
          display: 'flex',
          gap: '2px',
          background: 'rgba(255, 255, 255, 0.90)',
          backdropFilter: 'blur(4px)',
          padding: '2px 4px',
          borderRadius: '6px',
          border: '1px solid #CBD5E1',
          boxShadow: '0 1px 2px rgba(0,0,0,0.06)'
        }}>
          <button
            type="button"
            onClick={handleZoomIn}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 7px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="확대 (Zoom In)"
          >
            🔍+
          </button>
          <button
            type="button"
            onClick={handleZoomOut}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 7px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="축소 (Zoom Out)"
          >
            🔍-
          </button>
          <button
            type="button"
            onClick={handleRotateLeft}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 7px',
              fontSize: '11px',
              fontWeight: 600,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="좌회전 (Rotate Left 30°)"
          >
            ↶ 30°
          </button>
          <button
            type="button"
            onClick={handleRotateRight}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 7px',
              fontSize: '11px',
              fontWeight: 600,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="우회전 (Rotate Right 30°)"
          >
            ↷ 30°
          </button>
          <button
            type="button"
            onClick={handlePitchUp}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 5px',
              fontSize: '11px',
              fontWeight: 600,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="탑뷰로 기울이기 (Tilt Up)"
          >
            ⬆️
          </button>
          <button
            type="button"
            onClick={handlePitchDown}
            style={{
              background: '#F1F5F9',
              border: '1px solid #E2E8F0',
              borderRadius: '4px',
              padding: '3px 5px',
              fontSize: '11px',
              fontWeight: 600,
              color: '#1E293B',
              cursor: 'pointer'
            }}
            title="사이드뷰로 기울이기 (Tilt Down)"
          >
            ⬇️
          </button>
        </div>

        {/* 🧭 카메라 표준 뷰포트 프리셋 버튼 모음 */}
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            background: 'rgba(255, 255, 255, 0.90)',
            backdropFilter: 'blur(4px)',
            border: '1px solid #CBD5E1',
            borderRadius: '6px',
            padding: '2px',
            gap: '2px',
            boxShadow: '0 1px 2px rgba(0,0,0,0.05)'
          }}
          title="카메라 시점 프리셋"
        >
          <button
            type="button"
            onClick={() => handleSetPresetView('iso')}
            style={{
              background: '#F1F5F9',
              border: 'none',
              borderRadius: '4px',
              padding: '3px 6px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#334155',
              cursor: 'pointer'
            }}
            title="등각 입체뷰 (Isometric)"
          >
            🧭 입체
          </button>
          <button
            type="button"
            onClick={() => handleSetPresetView('top')}
            style={{
              background: '#F1F5F9',
              border: 'none',
              borderRadius: '4px',
              padding: '3px 6px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#334155',
              cursor: 'pointer'
            }}
            title="위에서 내려다보기 (Top View)"
          >
            ⬆️ 탑
          </button>
          <button
            type="button"
            onClick={() => handleSetPresetView('front')}
            style={{
              background: '#F1F5F9',
              border: 'none',
              borderRadius: '4px',
              padding: '3px 6px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#334155',
              cursor: 'pointer'
            }}
            title="정면에서 바라보기 (Front View)"
          >
            👁️ 정면
          </button>
          <button
            type="button"
            onClick={() => handleSetPresetView('side')}
            style={{
              background: '#F1F5F9',
              border: 'none',
              borderRadius: '4px',
              padding: '3px 6px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#334155',
              cursor: 'pointer'
            }}
            title="측면에서 바라보기 (Side View)"
          >
            👈 측면
          </button>
        </div>

        <button
          type="button"
          onClick={handleResetView}
          style={{
            background: 'rgba(255, 255, 255, 0.90)',
            backdropFilter: 'blur(4px)',
            border: '1px solid #CBD5E1',
            borderRadius: '6px',
            padding: '4px 8px',
            fontSize: '11px',
            fontWeight: 600,
            color: '#475569',
            cursor: 'pointer',
            boxShadow: '0 1px 2px rgba(0,0,0,0.05)'
          }}
          title="시점 초기화"
        >
          🔄 초기화
        </button>

        {/* 📸 3D 고화질 PNG 직접 다운로드 */}
        <button
          type="button"
          onClick={handleDownloadPNG}
          disabled={isCapturing}
          style={{
            background: '#059669',
            border: 'none',
            borderRadius: '6px',
            padding: '4px 10px',
            fontSize: '11px',
            fontWeight: 700,
            color: '#FFFFFF',
            cursor: isCapturing ? 'not-allowed' : 'pointer',
            display: 'flex',
            alignItems: 'center',
            gap: '4px',
            boxShadow: '0 2px 4px rgba(5,150,105,0.3)',
            opacity: isCapturing ? 0.6 : 1
          }}
          title="현재 3D 렌더링 화면을 고해상도 PNG 파일로 저장"
        >
          📸 PNG 저장
        </button>

        {onCapture && (
          <button
            type="button"
            onClick={handleCapture}
            disabled={isCapturing}
            style={{
              background: '#2563EB',
              border: 'none',
              borderRadius: '6px',
              padding: '4px 10px',
              fontSize: '11px',
              fontWeight: 700,
              color: '#FFFFFF',
              cursor: isCapturing ? 'not-allowed' : 'pointer',
              display: 'flex',
              alignItems: 'center',
              gap: '4px',
              boxShadow: '0 2px 4px rgba(37,99,235,0.3)',
              opacity: isCapturing ? 0.6 : 1
            }}
          >
            📸 3D 스냅샷 첨부
          </button>
        )}

        {/* ⛶ 전체화면 확대 버튼 */}
        <button
          type="button"
          onClick={handleToggleFullscreen}
          style={{
            background: 'rgba(255, 255, 255, 0.90)',
            backdropFilter: 'blur(4px)',
            border: '1px solid #CBD5E1',
            borderRadius: '6px',
            padding: '4px 8px',
            fontSize: '11px',
            fontWeight: 700,
            color: '#334155',
            cursor: 'pointer',
            boxShadow: '0 1px 2px rgba(0,0,0,0.05)'
          }}
          title={isFullscreen ? "전체화면 종료" : "3D 뷰어 전체화면 확대"}
        >
          {isFullscreen ? "🗗 축소" : "⛶ 전체화면"}
        </button>
      </div>

      {/* Guide Note */}
      <div
        style={{
          position: 'absolute',
          bottom: '8px',
          left: '10px',
          fontSize: '11px',
          color: '#64748B',
          pointerEvents: 'none',
          background: 'rgba(255, 255, 255, 0.7)',
          padding: '2px 6px',
          borderRadius: '4px'
        }}
      >
        🖱️ 마우스 드래그로 360° 회전 · 휠로 확대/축소
      </div>
    </div>
  );
});

export default PackagingViewer3D;
