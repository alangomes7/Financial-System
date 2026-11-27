(globalThis.TURBOPACK||(globalThis.TURBOPACK=[])).push(["object"==typeof document?document.currentScript:void 0,[22016,(t,e,o)=>{t.i(47167),Object.defineProperty(o,"__esModule",{value:!0});var a={default:function(){return _},useLinkStatus:function(){return v}};for(var r in a)Object.defineProperty(o,r,{enumerable:!0,get:a[r]});let n=t.r(90809),s=t.r(43476),i=n._(t.r(71645)),l=t.r(95057),f=t.r(8372),c=t.r(18581),u=t.r(18967),d=t.r(5550),p=t.r(88540),y=t.r(91949),m=t.r(73668),g=t.r(9396);function _(e){var o;let a,r,n,[_,v]=(0,i.useOptimistic)(y.IDLE_LINK_STATUS),b=(0,i.useRef)(null),{href:T,as:x,children:k,prefetch:E=null,passHref:w,replace:I,shallow:C,scroll:L,onClick:O,onMouseEnter:P,onTouchStart:S,legacyBehavior:N=!1,onNavigate:$,transitionTypes:A,ref:R,unstable_dynamicOnHover:z,...M}=e;a=k,N&&("string"==typeof a||"number"==typeof a)&&(a=(0,s.jsx)("a",{children:a}));let j=i.default.useContext(f.AppRouterContext),D=!1!==E,B=!1===E?"none":!0===E?"full":"auto",U="none"!==B&&"full"===B?g.FetchStrategy.Full:g.FetchStrategy.PPR,F="string"==typeof(o=x||T)?o:(0,l.formatUrl)(o);if(N){if(a?.$$typeof===Symbol.for("react.lazy"))throw Error("`<Link legacyBehavior>` received a direct child that is either a Server Component, or JSX that was loaded with React.lazy(). This is not supported. Either remove legacyBehavior, or make the direct child a Client Component that renders the Link's `<a>` tag.");r=i.default.Children.only(a)}let K=N?r&&"object"==typeof r&&r.ref:R,X,H=i.default.useCallback(t=>(null!==j&&(b.current=(0,y.mountLinkInstance)(t,F,j,U,D,v,X)),()=>{b.current&&((0,y.unmountLinkForCurrentNavigation)(b.current),b.current=null),(0,y.unmountPrefetchableInstance)(t)}),[D,F,j,U,v,X]),V={ref:(0,c.useMergedRef)(H,K),onClick(e){N||"function"!=typeof O||O(e),N&&r.props&&"function"==typeof r.props.onClick&&r.props.onClick(e),!j||e.defaultPrevented||function(e,o,a,r,n,s,i,l="none"){if("u">typeof window){let f,{nodeName:c}=e.currentTarget;if("A"===c.toUpperCase()&&((f=e.currentTarget.getAttribute("target"))&&"_self"!==f||e.metaKey||e.ctrlKey||e.shiftKey||e.altKey||e.nativeEvent&&2===e.nativeEvent.which)||e.currentTarget.hasAttribute("download"))return;if(!(0,m.isLocalURL)(o)){r&&(e.preventDefault(),location.replace(o));return}if(e.preventDefault(),s){let t=!1;if(s({preventDefault:()=>{t=!0}}),t)return}let{navigate:u}=t.r(32916);u(o,r?"replace":"push",!1===n?p.ScrollBehavior.NoScroll:p.ScrollBehavior.Default,a.current,i,l)}}(e,F,b,I,L,$,A,B)},onMouseEnter(t){N||"function"!=typeof P||P(t),N&&r.props&&"function"==typeof r.props.onMouseEnter&&r.props.onMouseEnter(t),j&&D&&(0,y.onNavigationIntent)(t.currentTarget,!0===z)},onTouchStart:function(t){N||"function"!=typeof S||S(t),N&&r.props&&"function"==typeof r.props.onTouchStart&&r.props.onTouchStart(t),j&&D&&(0,y.onNavigationIntent)(t.currentTarget,!0===z)}};return(0,u.isAbsoluteUrl)(F)?V.href=F:N&&!w&&("a"!==r.type||"href"in r.props)||(V.href=(0,d.addBasePath)(F)),n=N?i.default.cloneElement(r,V):(0,s.jsx)("a",{...M,...V,children:a}),(0,s.jsx)(h.Provider,{value:_,children:n})}let h=(0,i.createContext)(y.IDLE_LINK_STATUS),v=()=>(0,i.useContext)(h);("function"==typeof o.default||"object"==typeof o.default&&null!==o.default)&&void 0===o.default.__esModule&&(Object.defineProperty(o.default,"__esModule",{value:!0}),Object.assign(o.default,o),e.exports=o.default)},18581,(t,e,o)=>{Object.defineProperty(o,"__esModule",{value:!0}),Object.defineProperty(o,"useMergedRef",{enumerable:!0,get:function(){return r}});let a=t.r(71645);function r(t,e){let o=(0,a.useRef)(null),r=(0,a.useRef)(null);return(0,a.useCallback)(a=>{if(null===a){let t=o.current;t&&(o.current=null,t());let e=r.current;e&&(r.current=null,e())}else t&&(o.current=n(t,a)),e&&(r.current=n(e,a))},[t,e])}function n(t,e){if("function"!=typeof t)return t.current=e,()=>{t.current=null};{let o=t(e);return"function"==typeof o?o:()=>t(null)}}("function"==typeof o.default||"object"==typeof o.default&&null!==o.default)&&void 0===o.default.__esModule&&(Object.defineProperty(o.default,"__esModule",{value:!0}),Object.assign(o.default,o),e.exports=o.default)},95057,(t,e,o)=>{t.i(47167),Object.defineProperty(o,"__esModule",{value:!0});var a={formatUrl:function(){return i},formatWithValidation:function(){return f},urlObjectKeys:function(){return l}};for(var r in a)Object.defineProperty(o,r,{enumerable:!0,get:a[r]});let n=t.r(90809)._(t.r(98183)),s=/https?|ftp|gopher|file/;function i(t){let{auth:e,hostname:o}=t,a=t.protocol||"",r=t.pathname||"",i=t.hash||"",l=t.query||"",f=!1;e=e?encodeURIComponent(e).replace(/%3A/i,":")+"@":"",t.host?f=e+t.host:o&&(f=e+(~o.indexOf(":")?`[${o}]`:o),t.port&&(f+=":"+t.port)),l&&"object"==typeof l&&(l=String(n.urlQueryToSearchParams(l)));let c=t.search||l&&`?${l}`||"";return a&&!a.endsWith(":")&&(a+=":"),t.slashes||(!a||s.test(a))&&!1!==f?(f="//"+(f||""),r&&"/"!==r[0]&&(r="/"+r)):f||(f=""),i&&"#"!==i[0]&&(i="#"+i),c&&"?"!==c[0]&&(c="?"+c),r=r.replace(/[?#]/g,encodeURIComponent),c=c.replace("#","%23"),`${a}${f}${r}${c}${i}`}let l=["auth","hash","host","hostname","href","path","pathname","port","protocol","query","search","slashes"];function f(t){return i(t)}},73668,(t,e,o)=>{Object.defineProperty(o,"__esModule",{value:!0}),Object.defineProperty(o,"isLocalURL",{enumerable:!0,get:function(){return n}});let a=t.r(18967),r=t.r(52817);function n(t){if(!(0,a.isAbsoluteUrl)(t))return!0;try{let e=(0,a.getLocationOrigin)(),o=new URL(t,e);return o.origin===e&&(0,r.hasBasePath)(o.pathname)}catch(t){return!1}}},18967,(t,e,o)=>{t.i(47167),Object.defineProperty(o,"__esModule",{value:!0});var a={DecodeError:function(){return _},MiddlewareNotFoundError:function(){return T},MissingStaticPage:function(){return b},NormalizeError:function(){return h},PageNotFoundError:function(){return v},SP:function(){return m},ST:function(){return g},WEB_VITALS:function(){return n},execOnce:function(){return s},getDisplayName:function(){return u},getLocationOrigin:function(){return f},getURL:function(){return c},isAbsoluteUrl:function(){return l},isResSent:function(){return d},loadGetInitialProps:function(){return y},normalizeRepeatedSlashes:function(){return p},stringifyError:function(){return x}};for(var r in a)Object.defineProperty(o,r,{enumerable:!0,get:a[r]});let n=["CLS","FCP","INP","LCP","TTFB"];function s(t){let e,o=!1;return(...a)=>(o||(o=!0,e=t(...a)),e)}let i=/^[a-zA-Z][a-zA-Z\d+\-.]*?:/,l=t=>{let e=t.charCodeAt(0);return!!(e>=65&&e<=90||e>=97&&e<=122)&&i.test(t)};function f(){let{protocol:t,hostname:e,port:o}=window.location;return`${t}//${e}${o?":"+o:""}`}function c(){let{href:t}=window.location,e=f();return t.substring(e.length)}function u(t){return"string"==typeof t?t:t.displayName||t.name||"Unknown"}function d(t){return t.finished||t.headersSent}function p(t){let e=t.split("?");return e[0].replace(/\\/g,"/").replace(/\/\/+/g,"/")+(e[1]?`?${e.slice(1).join("?")}`:"")}async function y(t,e){let o=e.res||e.ctx&&e.ctx.res;if(!t.getInitialProps)return e.ctx&&e.Component?{pageProps:await y(e.Component,e.ctx)}:{};let a=await t.getInitialProps(e);if(o&&d(o))return a;if(!a)throw Error(`"${u(t)}.getInitialProps()" should resolve to an object. But found "${a}" instead.`);return a}let m="u">typeof performance,g=m&&["mark","measure","getEntriesByName"].every(t=>"function"==typeof performance[t]);class _ extends Error{}class h extends Error{}class v extends Error{constructor(t){super(),this.code="ENOENT",this.name="PageNotFoundError",this.message=`Cannot find module for page: ${t}`}}class b extends Error{constructor(t,e){super(),this.message=`Failed to load static file for page: ${t} ${e}`}}class T extends Error{constructor(){super(),this.code="ENOENT",this.message="Cannot find the middleware module"}}function x(t){return JSON.stringify({message:t.message,stack:t.stack})}},94690,70319,9165,86909,t=>{var e=t.i(43476),o=t.i(71645),a=t.i(18566);let r=function(){for(var t,e,o=0,a="",r=arguments.length;o<r;o++)(t=arguments[o])&&(e=function t(e){var o,a,r="";if("string"==typeof e||"number"==typeof e)r+=e;else if("object"==typeof e)if(Array.isArray(e)){var n=e.length;for(o=0;o<n;o++)e[o]&&(a=t(e[o]))&&(r&&(r+=" "),r+=a)}else for(a in e)e[a]&&(r&&(r+=" "),r+=a);return r}(t))&&(a&&(a+=" "),a+=e);return a},n=t=>"number"==typeof t&&!isNaN(t),s=t=>"string"==typeof t||"function"==typeof t?t:null,i=t=>(0,o.isValidElement)(t)||"string"==typeof t||"function"==typeof t||n(t);function l({enter:t,exit:e,appendPosition:a=!1,collapse:r=!0,collapseDuration:n=300}){return function({children:s,position:i,preventExitTransition:l,done:f,nodeRef:c,isIn:u,playToast:d}){let p=a?`${t}--${i}`:t,y=a?`${e}--${i}`:e,m=(0,o.useRef)(0);return(0,o.useLayoutEffect)(()=>{let t=c.current,e=p.split(" "),o=a=>{a.target===c.current&&(d(),t.removeEventListener("animationend",o),t.removeEventListener("animationcancel",o),0===m.current&&"animationcancel"!==a.type&&t.classList.remove(...e))};t.classList.add(...e),t.addEventListener("animationend",o),t.addEventListener("animationcancel",o)},[]),(0,o.useEffect)(()=>{let t=c.current,e=()=>{t.removeEventListener("animationend",e),r?function(t,e,o=300){let{scrollHeight:a,style:r}=t;requestAnimationFrame(()=>{r.minHeight="initial",r.height=a+"px",r.transition=`all ${o}ms`,requestAnimationFrame(()=>{r.height="0",r.padding="0",r.margin="0",setTimeout(e,o)})})}(t,f,n):f()};u||(l?e():(m.current=1,t.className+=` ${y}`,t.addEventListener("animationend",e)))},[u]),o.default.createElement(o.default.Fragment,null,s)}}function f(t,e){return{content:c(t.content,t.props),containerId:t.props.containerId,id:t.props.toastId,theme:t.props.theme,type:t.props.type,data:t.props.data||{},isLoading:t.props.isLoading,icon:t.props.icon,reason:t.removalReason,status:e}}function c(t,e,a=!1){return(0,o.isValidElement)(t)&&"string"!=typeof t.type?(0,o.cloneElement)(t,{closeToast:e.closeToast,toastProps:e,data:e.data,isPaused:a}):"function"==typeof t?t({closeToast:e.closeToast,toastProps:e,data:e.data,isPaused:a}):t}function u({delay:t,isRunning:e,closeToast:a,type:n="default",hide:s,className:i,controlledProgress:l,progress:f,rtl:c,isIn:d,theme:p}){let y=s||l&&0===f,m={animationDuration:`${t}ms`,animationPlayState:e?"running":"paused"};l&&(m.transform=`scaleX(${f})`);let g=r("Toastify__progress-bar",l?"Toastify__progress-bar--controlled":"Toastify__progress-bar--animated",`Toastify__progress-bar-theme--${p}`,`Toastify__progress-bar--${n}`,{"Toastify__progress-bar--rtl":c}),_="function"==typeof i?i({rtl:c,type:n,defaultClassName:g}):r(g,i);return o.default.createElement("div",{className:"Toastify__progress-bar--wrp","data-hidden":y},o.default.createElement("div",{className:`Toastify__progress-bar--bg Toastify__progress-bar-theme--${p} Toastify__progress-bar--${n}`}),o.default.createElement("div",{role:"progressbar","aria-hidden":y?"true":"false","aria-label":"notification timer","aria-valuenow":l?Math.round(100*f):void 0,"aria-valuemin":0,"aria-valuemax":100,className:_,style:m,...{[l&&f>=1?"onTransitionEnd":"onAnimationEnd"]:l&&f<1?null:()=>{d&&a()}}}))}let d=1,p=()=>`${d++}`,y=new Map,m=[],g=new Set,_=t=>g.forEach(e=>e(t));function h(t,e){var o;if(e)return!!(null!=(o=y.get(e))&&o.isToastActive(t));let a=!1;return y.forEach(e=>{e.isToastActive(t)&&(a=!0)}),a}function v(t,e){i(t)&&(y.size>0||m.push({content:t,options:e}),y.forEach(o=>{o.buildToast(t,e)}))}function b(t,e){y.forEach(o=>{null!=e&&null!=e&&e.containerId&&(null==e?void 0:e.containerId)!==o.id||o.toggle(t,null==e?void 0:e.id)})}function T(t,e){return v(t,e),e.toastId}function x(t,e){var o;return{...e,type:e&&e.type||t,toastId:(o=e)&&("string"==typeof o.toastId||n(o.toastId))?o.toastId:p()}}function k(t){return(e,o)=>T(e,x(t,o))}function E(t,e){return T(t,x("default",e))}E.loading=(t,e)=>T(t,x("default",{isLoading:!0,autoClose:!1,closeOnClick:!1,closeButton:!1,draggable:!1,...e})),E.promise=function(t,{pending:e,error:o,success:a},r){let n;e&&(n="string"==typeof e?E.loading(e,r):E.loading(e.render,{...r,...e}));let s={isLoading:null,autoClose:null,closeOnClick:null,closeButton:null,draggable:null},i=(t,e,o)=>{if(null==e)return void E.dismiss(n);let a={type:t,...s,...r,data:o},i="string"==typeof e?{render:e}:e;return n?E.update(n,{...a,...i}):E(i.render,{...a,...i}),o},l="function"==typeof t?t():t;return l.then(t=>i("success",a,t)).catch(t=>i("error",o,t)),l},E.success=k("success"),E.info=k("info"),E.error=k("error"),E.warning=k("warning"),E.warn=E.warning,E.dark=(t,e)=>T(t,x("default",{theme:"dark",...e})),E.dismiss=function(t){if(y.size>0){let e;if(null==t||"string"==typeof(e=t)||n(e))y.forEach(e=>{e.removeToast(t)});else if(t&&("containerId"in t||"id"in t)){let e=y.get(t.containerId);e?e.removeToast(t.id):y.forEach(e=>{e.removeToast(t.id)})}}else m=m.filter(e=>null!=t&&e.options.toastId!==t)},E.clearWaitingQueue=(t={})=>{y.forEach(e=>{e.props.limit&&(!t.containerId||e.id===t.containerId)&&e.clearQueue()})},E.isActive=h,E.update=(t,e={})=>{let o=((t,{containerId:e})=>{var o;return null==(o=y.get(e||1))?void 0:o.toasts.get(t)})(t,e);if(o){let{props:a,content:r}=o,n={delay:100,...a,...e,toastId:e.toastId||t,updateId:p()};n.toastId!==t&&(n.staleId=t);let s=n.render||r;delete n.render,T(s,n)}},E.done=t=>{E.update(t,{progress:1})},E.onChange=function(t){return g.add(t),()=>{g.delete(t)}},E.play=t=>b(!0,t),E.pause=t=>b(!1,t);let w="u">typeof window?o.useLayoutEffect:o.useEffect,I=({theme:t,type:e,isLoading:a,...r})=>o.default.createElement("svg",{viewBox:"0 0 24 24",width:"100%",height:"100%",fill:"colored"===t?"currentColor":`var(--toastify-icon-color-${e})`,...r}),C={info:function(t){return o.default.createElement(I,t,o.default.createElement("path",{d:"M12 0a12 12 0 1012 12A12.013 12.013 0 0012 0zm.25 5a1.5 1.5 0 11-1.5 1.5 1.5 1.5 0 011.5-1.5zm2.25 13.5h-4a1 1 0 010-2h.75a.25.25 0 00.25-.25v-4.5a.25.25 0 00-.25-.25h-.75a1 1 0 010-2h1a2 2 0 012 2v4.75a.25.25 0 00.25.25h.75a1 1 0 110 2z"}))},warning:function(t){return o.default.createElement(I,t,o.default.createElement("path",{d:"M23.32 17.191L15.438 2.184C14.728.833 13.416 0 11.996 0c-1.42 0-2.733.833-3.443 2.184L.533 17.448a4.744 4.744 0 000 4.368C1.243 23.167 2.555 24 3.975 24h16.05C22.22 24 24 22.044 24 19.632c0-.904-.251-1.746-.68-2.44zm-9.622 1.46c0 1.033-.724 1.823-1.698 1.823s-1.698-.79-1.698-1.822v-.043c0-1.028.724-1.822 1.698-1.822s1.698.79 1.698 1.822v.043zm.039-12.285l-.84 8.06c-.057.581-.408.943-.897.943-.49 0-.84-.367-.896-.942l-.84-8.065c-.057-.624.25-1.095.779-1.095h1.91c.528.005.84.476.784 1.1z"}))},success:function(t){return o.default.createElement(I,t,o.default.createElement("path",{d:"M12 0a12 12 0 1012 12A12.014 12.014 0 0012 0zm6.927 8.2l-6.845 9.289a1.011 1.011 0 01-1.43.188l-4.888-3.908a1 1 0 111.25-1.562l4.076 3.261 6.227-8.451a1 1 0 111.61 1.183z"}))},error:function(t){return o.default.createElement(I,t,o.default.createElement("path",{d:"M11.983 0a12.206 12.206 0 00-8.51 3.653A11.8 11.8 0 000 12.207 11.779 11.779 0 0011.8 24h.214A12.111 12.111 0 0024 11.791 11.766 11.766 0 0011.983 0zM10.5 16.542a1.476 1.476 0 011.449-1.53h.027a1.527 1.527 0 011.523 1.47 1.475 1.475 0 01-1.449 1.53h-.027a1.529 1.529 0 01-1.523-1.47zM11 12.5v-6a1 1 0 012 0v6a1 1 0 11-2 0z"}))},spinner:function(){return o.default.createElement("div",{className:"Toastify__spinner"})}},L=(t,e=!1)=>({enter:`Toastify--animate Toastify__${t}-enter`,exit:`Toastify--animate Toastify__${t}-exit`,appendPosition:e}),O=({children:t,isIn:e,done:a,playToast:r})=>((0,o.useLayoutEffect)(()=>{r()},[]),(0,o.useEffect)(()=>{e||a()},[e]),o.default.createElement(o.default.Fragment,null,t)),P=l(L("bounce",!0)),S=(l(L("slide",!0)),l(L("zoom")),l(L("flip")),t=>{let{isRunning:e,preventExitTransition:a,toastRef:n,eventHandlers:s,playToast:i}=function(t){var e,a;let[r,n]=(0,o.useState)(!1),[s,i]=(0,o.useState)(!1),l=(0,o.useRef)(null),f=(0,o.useRef)({start:0,delta:0,removalDistance:0,canCloseOnClick:!0,canDrag:!1,didMove:!1}).current,{autoClose:c,pauseOnHover:u,closeToast:d,onClick:p,closeOnClick:m}=t;function g(){n(!0)}function _(){n(!1)}function h(e){let o=l.current;if(f.canDrag&&o){f.didMove=!0,r&&_(),"x"===t.draggableDirection?f.delta=e.clientX-f.start:f.delta=e.clientY-f.start,f.start!==e.clientX&&(f.canCloseOnClick=!1);let a="x"===t.draggableDirection?`${f.delta}px, var(--y)`:`0, calc(${f.delta}px + var(--y))`;o.style.transform=`translate3d(${a},0)`,o.style.opacity=`${1-Math.abs(f.delta/f.removalDistance)}`}}function v(){document.removeEventListener("pointermove",h),document.removeEventListener("pointerup",v);let e=l.current;if(f.canDrag&&f.didMove&&e){if(f.canDrag=!1,Math.abs(f.delta)>f.removalDistance){i(!0),t.closeToast(!0),t.collapseAll();return}e.style.transition="transform 0.2s, opacity 0.2s",e.style.removeProperty("transform"),e.style.removeProperty("opacity")}}e={id:t.toastId,containerId:t.containerId,fn:n},null==(a=y.get(e.containerId||1))||a.setToggle(e.id,e.fn),(0,o.useEffect)(()=>{if(t.pauseOnFocusLoss)return document.hasFocus()||_(),window.addEventListener("focus",g),window.addEventListener("blur",_),()=>{window.removeEventListener("focus",g),window.removeEventListener("blur",_)}},[t.pauseOnFocusLoss]);let b={onPointerDown:function(e){if(!0===t.draggable||t.draggable===e.pointerType){f.didMove=!1,document.addEventListener("pointermove",h),document.addEventListener("pointerup",v);let o=l.current;f.canCloseOnClick=!0,f.canDrag=!0,o.style.transition="none","x"===t.draggableDirection?(f.start=e.clientX,f.removalDistance=o.offsetWidth*(t.draggablePercent/100)):(f.start=e.clientY,f.removalDistance=o.offsetHeight*(80===t.draggablePercent?1.5*t.draggablePercent:t.draggablePercent)/100)}},onPointerUp:function(e){let{top:o,bottom:a,left:r,right:n}=l.current.getBoundingClientRect();"mouse"===e.pointerType&&t.pauseOnHover&&e.clientX>=r&&e.clientX<=n&&e.clientY>=o&&e.clientY<=a?_():g()}};return c&&u&&(b.onMouseEnter=_,t.stacked||(b.onMouseLeave=g)),m&&(b.onClick=t=>{p&&p(t),f.canCloseOnClick&&d(!0)}),{playToast:g,pauseToast:_,isRunning:r,preventExitTransition:s,toastRef:l,eventHandlers:b}}(t),{closeButton:l,children:f,autoClose:d,onClick:p,type:m,hideProgressBar:g,closeToast:_,transition:h,position:v,className:b,style:T,progressClassName:x,updateId:k,role:E,progress:w,rtl:I,toastId:L,deleteToast:P,isIn:S,isLoading:N,closeOnClick:$,theme:A,ariaLabel:R}=t,z=r("Toastify__toast",`Toastify__toast-theme--${A}`,`Toastify__toast--${m}`,{"Toastify__toast--rtl":I},{"Toastify__toast--close-on-click":$}),M="function"==typeof b?b({rtl:I,position:v,type:m,defaultClassName:z}):r(z,b),j=function({theme:t,type:e,isLoading:a,icon:r}){let n=null,s={theme:t,type:e};return!1===r||("function"==typeof r?n=r({...s,isLoading:a}):(0,o.isValidElement)(r)?n=(0,o.cloneElement)(r,s):a?n=C.spinner():e in C&&(n=C[e](s))),n}(t),D=!!w||!d,B={closeToast:_,type:m,theme:A},U=null;return!1===l||(U="function"==typeof l?l(B):(0,o.isValidElement)(l)?(0,o.cloneElement)(l,B):function({closeToast:t,theme:e,ariaLabel:a="close"}){return o.default.createElement("button",{className:`Toastify__close-button Toastify__close-button--${e}`,type:"button",onClick:e=>{e.stopPropagation(),t(!0)},"aria-label":a},o.default.createElement("svg",{"aria-hidden":"true",viewBox:"0 0 14 16"},o.default.createElement("path",{fillRule:"evenodd",d:"M7.71 8.23l3.75 3.75-1.48 1.48-3.75-3.75-3.75 3.75L1 11.98l3.75-3.75L1 4.48 2.48 3l3.75 3.75L9.98 3l1.48 1.48-3.75 3.75z"})))}(B)),o.default.createElement(h||O,{isIn:S,done:P,position:v,preventExitTransition:a,nodeRef:n,playToast:i},o.default.createElement("div",{id:L,tabIndex:0,onClick:p,"data-in":S,className:M,...s,style:T,ref:n,...S&&{role:E,"aria-label":R}},null!=j&&o.default.createElement("div",{className:r("Toastify__toast-icon",{"Toastify--animate-icon Toastify__zoom-enter":!N})},j),c(f,t,!e),U,!t.customProgressBar&&o.default.createElement(u,{...k&&!D?{key:`p-${k}`}:{},rtl:I,theme:A,delay:d,isRunning:e,isIn:S,closeToast:_,hide:g,type:m,className:x,controlledProgress:D,progress:w||0})))}),N={position:"top-right",transition:P,autoClose:5e3,closeButton:!0,pauseOnHover:!0,pauseOnFocusLoss:!0,draggable:"touch",draggablePercent:80,draggableDirection:"x",role:"alert",theme:"light","aria-label":"Notifications Alt+T",hotKeys:t=>t.altKey&&"KeyT"===t.code};function $(t){let e={...N,...t},a=t.stacked,[l,c]=(0,o.useState)(!0),u=(0,o.useRef)(null),{getToastToRender:d,isToastActive:p,count:g}=function(t){var e;let a,{subscribe:r,getSnapshot:l,setProps:c}=(0,o.useRef)((a=t.containerId||1,{subscribe(e){let o,r,l,c,u,d,p,g,h,b,T,x=(o=1,r=0,l=[],c=[],u=t,d=new Map,p=new Set,g=()=>{c=Array.from(d.values()),p.forEach(t=>t())},h=t=>{var e,o;t.isActive&&(null==(e=t.props)||null==(o=e.onClose)||o.call(e,t.removalReason),t.isActive=!1,_(f(t,"removed")))},b=t=>{if(null==t)d.forEach(h);else{let e=d.get(t);e&&h(e)}g()},T=t=>{var e,o;let{toastId:a,updateId:r}=t.props,n=null==r;t.staleId&&d.delete(t.staleId),t.isActive=!0,d.set(a,t),g(),_(f(t,n?"added":"updated")),n&&(null==(e=(o=t.props).onOpen)||e.call(o))},{id:a,props:u,observe:t=>(p.add(t),()=>p.delete(t)),toggle:(t,e)=>{d.forEach(o=>{var a;null!=e&&e!==o.props.toastId||null==(a=o.toggle)||a.call(o,t)})},removeToast:b,toasts:d,clearQueue:()=>{r-=l.length,l=[]},buildToast:(t,e)=>{let f,c;if((({containerId:t,toastId:e,updateId:o})=>{let r=d.has(e)&&null==o;return(t?t!==a:1!==a)||r})(e))return;let{toastId:p,updateId:y,data:m,staleId:_,delay:h}=e,v=null==y;v&&r++;let x={...u,style:u.toastStyle,key:o++,...Object.fromEntries(Object.entries(e).filter(([t,e])=>null!=e)),toastId:p,updateId:y,data:m,isIn:!1,className:s(e.className||u.toastClassName),progressClassName:s(e.progressClassName||u.progressClassName),autoClose:!e.isLoading&&(f=e.autoClose,c=u.autoClose,!1===f||n(f)&&f>0?f:c),closeToast(t){let e=d.get(p);e&&(e.removalReason=t,b(p))},deleteToast(){null!=d.get(p)&&(d.delete(p),--r<0&&(r=0),l.length>0?T(l.shift()):g())}};x.closeButton=u.closeButton,!1===e.closeButton||i(e.closeButton)?x.closeButton=e.closeButton:!0===e.closeButton&&(x.closeButton=!i(u.closeButton)||u.closeButton);let k={content:t,props:x,staleId:_};u.limit&&u.limit>0&&r>u.limit&&v?l.push(k):n(h)?setTimeout(()=>{T(k)},h):T(k)},setProps(t){u=t},setToggle:(t,e)=>{let o=d.get(t);o&&(o.toggle=e)},isToastActive:t=>{var e;return null==(e=d.get(t))?void 0:e.isActive},getSnapshot:()=>c});y.set(a,x);let k=x.observe(e);return m.forEach(t=>v(t.content,t.options)),m=[],()=>{k(),y.delete(a)}},setProps(t){var e;null==(e=y.get(a))||e.setProps(t)},getSnapshot(){var t;return null==(t=y.get(a))?void 0:t.getSnapshot()}})).current;c(t);let u=null==(e=(0,o.useSyncExternalStore)(r,l,l))?void 0:e.slice();return{getToastToRender:function(e){if(!u)return[];let o=new Map;return t.newestOnTop&&u.reverse(),u.forEach(t=>{let{position:e}=t.props;o.has(e)||o.set(e,[]),o.get(e).push(t)}),Array.from(o,t=>e(t[0],t[1]))},isToastActive:h,count:null==u?void 0:u.length}}(e),{className:b,style:T,rtl:x,containerId:k,hotKeys:I}=e;function C(){a&&(c(!0),E.play())}return w(()=>{if(a){var t;let o=u.current.querySelectorAll('[data-in="true"]'),a=null==(t=e.position)?void 0:t.includes("top"),r=0,n=0;Array.from(o).reverse().forEach((t,e)=>{t.classList.add("Toastify__toast--stacked"),e>0&&(t.dataset.collapsed=`${l}`),t.dataset.pos||(t.dataset.pos=a?"top":"bot");let o=r*(l?.2:1)+(l?0:12*e),s=Math.max(.5,1-(l?n:0));t.style.setProperty("--y",`${a?o:-1*o}px`),t.style.setProperty("--g","12"),t.style.setProperty("--s",`${s}`),r+=t.offsetHeight,n+=.025})}},[l,g,a]),(0,o.useEffect)(()=>{function t(t){let e=u.current;if(I(t)){var o;null==e||null==(o=e.querySelector('[tabIndex="0"]'))||o.focus(),c(!1),E.pause()}"Escape"===t.key&&(document.activeElement===e||null!=e&&e.contains(document.activeElement))&&(c(!0),E.play())}return document.addEventListener("keydown",t),()=>{document.removeEventListener("keydown",t)}},[I]),o.default.createElement("section",{ref:u,className:"Toastify",id:k,onMouseEnter:()=>{a&&(c(!1),E.pause())},onMouseLeave:C,"aria-live":"polite","aria-atomic":"false","aria-relevant":"additions text","aria-label":e["aria-label"]},d((t,e)=>{var n;let i,l=e.length?{...T}:{...T,pointerEvents:"none"};return o.default.createElement("div",{tabIndex:-1,className:(n=t,i=r("Toastify__toast-container",`Toastify__toast-container--${n}`,{"Toastify__toast-container--rtl":x}),"function"==typeof b?b({position:n,rtl:x,defaultClassName:i}):r(i,s(b))),"data-stacked":a,style:l,key:`c-${t}`},e.map(({content:t,props:e})=>o.default.createElement(S,{...e,stacked:a,collapseAll:C,isIn:p(e.toastId,e.containerId),key:`t-${e.key}`},t)))}))}var A=`:root {
  --toastify-color-light: #fff;
  --toastify-color-dark: #121212;
  --toastify-color-info: #3498db;
  --toastify-color-success: #07bc0c;
  --toastify-color-warning: #f1c40f;
  --toastify-color-error: hsl(6, 78%, 57%);
  --toastify-color-transparent: rgba(255, 255, 255, 0.7);

  --toastify-icon-color-info: var(--toastify-color-info);
  --toastify-icon-color-success: var(--toastify-color-success);
  --toastify-icon-color-warning: var(--toastify-color-warning);
  --toastify-icon-color-error: var(--toastify-color-error);

  --toastify-container-width: fit-content;
  --toastify-toast-width: 320px;
  --toastify-toast-offset: 16px;
  --toastify-toast-top: max(var(--toastify-toast-offset), env(safe-area-inset-top));
  --toastify-toast-right: max(var(--toastify-toast-offset), env(safe-area-inset-right));
  --toastify-toast-left: max(var(--toastify-toast-offset), env(safe-area-inset-left));
  --toastify-toast-bottom: max(var(--toastify-toast-offset), env(safe-area-inset-bottom));
  --toastify-toast-background: #fff;
  --toastify-toast-padding: 14px;
  --toastify-toast-min-height: 64px;
  --toastify-toast-max-height: 800px;
  --toastify-toast-bd-radius: 6px;
  --toastify-toast-shadow: 0px 4px 12px rgba(0, 0, 0, 0.1);
  --toastify-font-family: sans-serif;
  --toastify-z-index: 9999;
  --toastify-text-color-light: #757575;
  --toastify-text-color-dark: #fff;

  /* Used only for colored theme */
  --toastify-text-color-info: #fff;
  --toastify-text-color-success: #fff;
  --toastify-text-color-warning: #fff;
  --toastify-text-color-error: #fff;

  --toastify-spinner-color: #616161;
  --toastify-spinner-color-empty-area: #e0e0e0;
  --toastify-color-progress-light: linear-gradient(to right, #4cd964, #5ac8fa, #007aff, #34aadc, #5856d6, #ff2d55);
  --toastify-color-progress-dark: #bb86fc;
  --toastify-color-progress-info: var(--toastify-color-info);
  --toastify-color-progress-success: var(--toastify-color-success);
  --toastify-color-progress-warning: var(--toastify-color-warning);
  --toastify-color-progress-error: var(--toastify-color-error);
  /* used to control the opacity of the progress trail */
  --toastify-color-progress-bgo: 0.2;
}

.Toastify__toast-container {
  z-index: var(--toastify-z-index);
  -webkit-transform: translate3d(0, 0, var(--toastify-z-index));
  position: fixed;
  width: var(--toastify-container-width);
  box-sizing: border-box;
  color: #fff;
  display: flex;
  flex-direction: column;
}

.Toastify__toast-container--top-left {
  top: var(--toastify-toast-top);
  left: var(--toastify-toast-left);
}
.Toastify__toast-container--top-center {
  top: var(--toastify-toast-top);
  left: 50%;
  transform: translateX(-50%);
  align-items: center;
}
.Toastify__toast-container--top-right {
  top: var(--toastify-toast-top);
  right: var(--toastify-toast-right);
  align-items: end;
}
.Toastify__toast-container--bottom-left {
  bottom: var(--toastify-toast-bottom);
  left: var(--toastify-toast-left);
}
.Toastify__toast-container--bottom-center {
  bottom: var(--toastify-toast-bottom);
  left: 50%;
  transform: translateX(-50%);
  align-items: center;
}
.Toastify__toast-container--bottom-right {
  bottom: var(--toastify-toast-bottom);
  right: var(--toastify-toast-right);
  align-items: end;
}

.Toastify__toast {
  --y: 0px;
  position: relative;
  touch-action: none;
  width: var(--toastify-toast-width);
  min-height: var(--toastify-toast-min-height);
  box-sizing: border-box;
  margin-bottom: 1rem;
  padding: var(--toastify-toast-padding);
  border-radius: var(--toastify-toast-bd-radius);
  box-shadow: var(--toastify-toast-shadow);
  max-height: var(--toastify-toast-max-height);
  font-family: var(--toastify-font-family);
  /* webkit only issue #791 */
  z-index: 0;
  /* inner swag */
  display: flex;
  flex: 1 auto;
  align-items: center;
  word-break: break-word;
}

@media only screen and (max-width: 480px) {
  .Toastify__toast-container {
    width: 100vw;
    left: env(safe-area-inset-left);
    margin: 0;
  }
  .Toastify__toast-container--top-left,
  .Toastify__toast-container--top-center,
  .Toastify__toast-container--top-right {
    top: env(safe-area-inset-top);
    transform: translateX(0);
  }
  .Toastify__toast-container--bottom-left,
  .Toastify__toast-container--bottom-center,
  .Toastify__toast-container--bottom-right {
    bottom: env(safe-area-inset-bottom);
    transform: translateX(0);
  }
  .Toastify__toast-container--rtl {
    right: env(safe-area-inset-right);
    left: initial;
  }
  .Toastify__toast {
    --toastify-toast-width: 100%;
    margin-bottom: 0;
    border-radius: 0;
  }
}

.Toastify__toast-container[data-stacked='true'] {
  width: var(--toastify-toast-width);
}

@media only screen and (max-width: 480px) {
  .Toastify__toast-container[data-stacked='true'] {
    width: 100vw;
  }
}

.Toastify__toast--stacked {
  position: absolute;
  width: 100%;
  transform: translate3d(0, var(--y), 0) scale(var(--s));
  transition: transform 0.3s;
}

.Toastify__toast--stacked[data-collapsed] .Toastify__toast-body,
.Toastify__toast--stacked[data-collapsed] .Toastify__close-button {
  transition: opacity 0.1s;
}

.Toastify__toast--stacked[data-collapsed='false'] {
  overflow: visible;
}

.Toastify__toast--stacked[data-collapsed='true']:not(:last-child) > * {
  opacity: 0;
}

.Toastify__toast--stacked:after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  height: calc(var(--g) * 1px);
  bottom: 100%;
}

.Toastify__toast--stacked[data-pos='top'] {
  top: 0;
}

.Toastify__toast--stacked[data-pos='bot'] {
  bottom: 0;
}

.Toastify__toast--stacked[data-pos='bot'].Toastify__toast--stacked:before {
  transform-origin: top;
}

.Toastify__toast--stacked[data-pos='top'].Toastify__toast--stacked:before {
  transform-origin: bottom;
}

.Toastify__toast--stacked:before {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 100%;
  transform: scaleY(3);
  z-index: -1;
}

.Toastify__toast--rtl {
  direction: rtl;
}

.Toastify__toast--close-on-click {
  cursor: pointer;
}

.Toastify__toast-icon {
  margin-inline-end: 10px;
  width: 22px;
  flex-shrink: 0;
  display: flex;
}

.Toastify--animate {
  animation-fill-mode: both;
  animation-duration: 0.5s;
}

.Toastify--animate-icon {
  animation-fill-mode: both;
  animation-duration: 0.3s;
}

.Toastify__toast-theme--dark {
  background: var(--toastify-color-dark);
  color: var(--toastify-text-color-dark);
}

.Toastify__toast-theme--light {
  background: var(--toastify-color-light);
  color: var(--toastify-text-color-light);
}

.Toastify__toast-theme--auto {
  background: var(--toastify-color-light);
  color: var(--toastify-text-color-light);
}

.Toastify__toast-theme--colored.Toastify__toast--default {
  background: var(--toastify-color-light);
  color: var(--toastify-text-color-light);
}

.Toastify__toast-theme--colored.Toastify__toast--info {
  color: var(--toastify-text-color-info);
  background: var(--toastify-color-info);
}

.Toastify__toast-theme--colored.Toastify__toast--success {
  color: var(--toastify-text-color-success);
  background: var(--toastify-color-success);
}

.Toastify__toast-theme--colored.Toastify__toast--warning {
  color: var(--toastify-text-color-warning);
  background: var(--toastify-color-warning);
}

.Toastify__toast-theme--colored.Toastify__toast--error {
  color: var(--toastify-text-color-error);
  background: var(--toastify-color-error);
}

.Toastify__progress-bar-theme--light {
  background: var(--toastify-color-progress-light);
}

.Toastify__progress-bar-theme--dark {
  background: var(--toastify-color-progress-dark);
}

.Toastify__progress-bar-theme--auto {
  background: var(--toastify-color-progress-light);
}

.Toastify__progress-bar--info {
  background: var(--toastify-color-progress-info);
}

.Toastify__progress-bar--success {
  background: var(--toastify-color-progress-success);
}

.Toastify__progress-bar--warning {
  background: var(--toastify-color-progress-warning);
}

.Toastify__progress-bar--error {
  background: var(--toastify-color-progress-error);
}

.Toastify__progress-bar-theme--colored.Toastify__progress-bar--info,
.Toastify__progress-bar-theme--colored.Toastify__progress-bar--success,
.Toastify__progress-bar-theme--colored.Toastify__progress-bar--warning,
.Toastify__progress-bar-theme--colored.Toastify__progress-bar--error {
  background: var(--toastify-color-transparent);
}

.Toastify__close-button {
  color: #fff;
  position: absolute;
  top: 6px;
  right: 6px;
  background: transparent;
  outline: none;
  border: none;
  padding: 0;
  cursor: pointer;
  opacity: 0.7;
  transition: 0.3s ease;
  z-index: 1;
}

.Toastify__toast--rtl .Toastify__close-button {
  left: 6px;
  right: unset;
}

.Toastify__close-button--light {
  color: #000;
  opacity: 0.3;
}

.Toastify__close-button--auto {
  color: #000;
  opacity: 0.3;
}

@media (prefers-color-scheme: dark) {
  .Toastify__toast-theme--auto {
    background: var(--toastify-color-dark);
    color: var(--toastify-text-color-dark);
  }

  .Toastify__progress-bar-theme--auto {
    background: var(--toastify-color-progress-dark);
  }

  .Toastify__close-button--auto {
    color: #fff;
    opacity: 0.7;
  }
}

.Toastify__close-button > svg {
  fill: currentColor;
  height: 16px;
  width: 14px;
}

.Toastify__close-button:hover,
.Toastify__close-button:focus {
  opacity: 1;
}

@keyframes Toastify__trackProgress {
  0% {
    transform: scaleX(1);
  }
  100% {
    transform: scaleX(0);
  }
}

.Toastify__progress-bar {
  position: absolute;
  bottom: 0;
  left: 0;
  width: 100%;
  height: 100%;
  z-index: 1;
  opacity: 0.7;
  transform-origin: left;
}

.Toastify__progress-bar--animated {
  animation: Toastify__trackProgress linear 1 forwards;
}

.Toastify__progress-bar--controlled {
  transition: transform 0.2s;
}

.Toastify__progress-bar--rtl {
  right: 0;
  left: initial;
  transform-origin: right;
  border-bottom-left-radius: initial;
}

.Toastify__progress-bar--wrp {
  position: absolute;
  overflow: hidden;
  bottom: 0;
  left: 0;
  width: 100%;
  height: 5px;
  border-bottom-left-radius: var(--toastify-toast-bd-radius);
  border-bottom-right-radius: var(--toastify-toast-bd-radius);
}

.Toastify__progress-bar--wrp[data-hidden='true'] {
  opacity: 0;
}

.Toastify__progress-bar--bg {
  opacity: var(--toastify-color-progress-bgo);
  width: 100%;
  height: 100%;
}

.Toastify__spinner {
  width: 20px;
  height: 20px;
  box-sizing: border-box;
  border: 2px solid;
  border-radius: 100%;
  border-color: var(--toastify-spinner-color-empty-area);
  border-right-color: var(--toastify-spinner-color);
  animation: Toastify__spin 0.65s linear infinite;
}

@keyframes Toastify__bounceInRight {
  from,
  60%,
  75%,
  90%,
  to {
    animation-timing-function: cubic-bezier(0.215, 0.61, 0.355, 1);
  }
  from {
    opacity: 0;
    transform: translate3d(3000px, 0, 0);
  }
  60% {
    opacity: 1;
    transform: translate3d(-25px, 0, 0);
  }
  75% {
    transform: translate3d(10px, 0, 0);
  }
  90% {
    transform: translate3d(-5px, 0, 0);
  }
  to {
    transform: none;
  }
}

@keyframes Toastify__bounceOutRight {
  20% {
    opacity: 1;
    transform: translate3d(-20px, var(--y), 0);
  }
  to {
    opacity: 0;
    transform: translate3d(2000px, var(--y), 0);
  }
}

@keyframes Toastify__bounceInLeft {
  from,
  60%,
  75%,
  90%,
  to {
    animation-timing-function: cubic-bezier(0.215, 0.61, 0.355, 1);
  }
  0% {
    opacity: 0;
    transform: translate3d(-3000px, 0, 0);
  }
  60% {
    opacity: 1;
    transform: translate3d(25px, 0, 0);
  }
  75% {
    transform: translate3d(-10px, 0, 0);
  }
  90% {
    transform: translate3d(5px, 0, 0);
  }
  to {
    transform: none;
  }
}

@keyframes Toastify__bounceOutLeft {
  20% {
    opacity: 1;
    transform: translate3d(20px, var(--y), 0);
  }
  to {
    opacity: 0;
    transform: translate3d(-2000px, var(--y), 0);
  }
}

@keyframes Toastify__bounceInUp {
  from,
  60%,
  75%,
  90%,
  to {
    animation-timing-function: cubic-bezier(0.215, 0.61, 0.355, 1);
  }
  from {
    opacity: 0;
    transform: translate3d(0, 3000px, 0);
  }
  60% {
    opacity: 1;
    transform: translate3d(0, -20px, 0);
  }
  75% {
    transform: translate3d(0, 10px, 0);
  }
  90% {
    transform: translate3d(0, -5px, 0);
  }
  to {
    transform: translate3d(0, 0, 0);
  }
}

@keyframes Toastify__bounceOutUp {
  20% {
    transform: translate3d(0, calc(var(--y) - 10px), 0);
  }
  40%,
  45% {
    opacity: 1;
    transform: translate3d(0, calc(var(--y) + 20px), 0);
  }
  to {
    opacity: 0;
    transform: translate3d(0, -2000px, 0);
  }
}

@keyframes Toastify__bounceInDown {
  from,
  60%,
  75%,
  90%,
  to {
    animation-timing-function: cubic-bezier(0.215, 0.61, 0.355, 1);
  }
  0% {
    opacity: 0;
    transform: translate3d(0, -3000px, 0);
  }
  60% {
    opacity: 1;
    transform: translate3d(0, 25px, 0);
  }
  75% {
    transform: translate3d(0, -10px, 0);
  }
  90% {
    transform: translate3d(0, 5px, 0);
  }
  to {
    transform: none;
  }
}

@keyframes Toastify__bounceOutDown {
  20% {
    transform: translate3d(0, calc(var(--y) - 10px), 0);
  }
  40%,
  45% {
    opacity: 1;
    transform: translate3d(0, calc(var(--y) + 20px), 0);
  }
  to {
    opacity: 0;
    transform: translate3d(0, 2000px, 0);
  }
}

.Toastify__bounce-enter--top-left,
.Toastify__bounce-enter--bottom-left {
  animation-name: Toastify__bounceInLeft;
}

.Toastify__bounce-enter--top-right,
.Toastify__bounce-enter--bottom-right {
  animation-name: Toastify__bounceInRight;
}

.Toastify__bounce-enter--top-center {
  animation-name: Toastify__bounceInDown;
}

.Toastify__bounce-enter--bottom-center {
  animation-name: Toastify__bounceInUp;
}

.Toastify__bounce-exit--top-left,
.Toastify__bounce-exit--bottom-left {
  animation-name: Toastify__bounceOutLeft;
}

.Toastify__bounce-exit--top-right,
.Toastify__bounce-exit--bottom-right {
  animation-name: Toastify__bounceOutRight;
}

.Toastify__bounce-exit--top-center {
  animation-name: Toastify__bounceOutUp;
}

.Toastify__bounce-exit--bottom-center {
  animation-name: Toastify__bounceOutDown;
}

@keyframes Toastify__zoomIn {
  from {
    opacity: 0;
    transform: scale3d(0.3, 0.3, 0.3);
  }
  50% {
    opacity: 1;
  }
}

@keyframes Toastify__zoomOut {
  from {
    opacity: 1;
  }
  50% {
    opacity: 0;
    transform: translate3d(0, var(--y), 0) scale3d(0.3, 0.3, 0.3);
  }
  to {
    opacity: 0;
  }
}

.Toastify__zoom-enter {
  animation-name: Toastify__zoomIn;
}

.Toastify__zoom-exit {
  animation-name: Toastify__zoomOut;
}

@keyframes Toastify__flipIn {
  from {
    transform: perspective(400px) rotate3d(1, 0, 0, 90deg);
    animation-timing-function: ease-in;
    opacity: 0;
  }
  40% {
    transform: perspective(400px) rotate3d(1, 0, 0, -20deg);
    animation-timing-function: ease-in;
  }
  60% {
    transform: perspective(400px) rotate3d(1, 0, 0, 10deg);
    opacity: 1;
  }
  80% {
    transform: perspective(400px) rotate3d(1, 0, 0, -5deg);
  }
  to {
    transform: perspective(400px);
  }
}

@keyframes Toastify__flipOut {
  from {
    transform: translate3d(0, var(--y), 0) perspective(400px);
  }
  30% {
    transform: translate3d(0, var(--y), 0) perspective(400px) rotate3d(1, 0, 0, -20deg);
    opacity: 1;
  }
  to {
    transform: translate3d(0, var(--y), 0) perspective(400px) rotate3d(1, 0, 0, 90deg);
    opacity: 0;
  }
}

.Toastify__flip-enter {
  animation-name: Toastify__flipIn;
}

.Toastify__flip-exit {
  animation-name: Toastify__flipOut;
}

@keyframes Toastify__slideInRight {
  from {
    transform: translate3d(110%, 0, 0);
    visibility: visible;
  }
  to {
    transform: translate3d(0, var(--y), 0);
  }
}

@keyframes Toastify__slideInLeft {
  from {
    transform: translate3d(-110%, 0, 0);
    visibility: visible;
  }
  to {
    transform: translate3d(0, var(--y), 0);
  }
}

@keyframes Toastify__slideInUp {
  from {
    transform: translate3d(0, 110%, 0);
    visibility: visible;
  }
  to {
    transform: translate3d(0, var(--y), 0);
  }
}

@keyframes Toastify__slideInDown {
  from {
    transform: translate3d(0, -110%, 0);
    visibility: visible;
  }
  to {
    transform: translate3d(0, var(--y), 0);
  }
}

@keyframes Toastify__slideOutRight {
  from {
    transform: translate3d(0, var(--y), 0);
  }
  to {
    visibility: hidden;
    transform: translate3d(110%, var(--y), 0);
  }
}

@keyframes Toastify__slideOutLeft {
  from {
    transform: translate3d(0, var(--y), 0);
  }
  to {
    visibility: hidden;
    transform: translate3d(-110%, var(--y), 0);
  }
}

@keyframes Toastify__slideOutDown {
  from {
    transform: translate3d(0, var(--y), 0);
  }
  to {
    visibility: hidden;
    transform: translate3d(0, 500px, 0);
  }
}

@keyframes Toastify__slideOutUp {
  from {
    transform: translate3d(0, var(--y), 0);
  }
  to {
    visibility: hidden;
    transform: translate3d(0, -500px, 0);
  }
}

.Toastify__slide-enter--top-left,
.Toastify__slide-enter--bottom-left {
  animation-name: Toastify__slideInLeft;
}

.Toastify__slide-enter--top-right,
.Toastify__slide-enter--bottom-right {
  animation-name: Toastify__slideInRight;
}

.Toastify__slide-enter--top-center {
  animation-name: Toastify__slideInDown;
}

.Toastify__slide-enter--bottom-center {
  animation-name: Toastify__slideInUp;
}

.Toastify__slide-exit--top-left,
.Toastify__slide-exit--bottom-left {
  animation-name: Toastify__slideOutLeft;
  animation-timing-function: ease-in;
  animation-duration: 0.3s;
}

.Toastify__slide-exit--top-right,
.Toastify__slide-exit--bottom-right {
  animation-name: Toastify__slideOutRight;
  animation-timing-function: ease-in;
  animation-duration: 0.3s;
}

.Toastify__slide-exit--top-center {
  animation-name: Toastify__slideOutUp;
  animation-timing-function: ease-in;
  animation-duration: 0.3s;
}

.Toastify__slide-exit--bottom-center {
  animation-name: Toastify__slideOutDown;
  animation-timing-function: ease-in;
  animation-duration: 0.3s;
}

@keyframes Toastify__spin {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}
`;let R=new Map;function z(t="http://localhost:8080/api/v1"){return(t?.trim()||"http://localhost:8080/api/v1").replace(/\/+$/,"")}t.s(["z",0,function(t){return((t,e,o=!1)=>{w(()=>{if(!t||typeof document>"u")return;let a=document,r=R.get(a);if(r){e&&r.setAttribute("nonce",e);return}let n=a.createElement("style");n.textContent=t,e&&n.setAttribute("nonce",e),o?a.head.appendChild(n):a.head.prepend(n),R.set(a,n)},[e])})(A,t.nonce,t.appendStyleSheet),o.default.createElement($,t)},"c",0,E],70319),t.s(["f",0,z],9165);class M extends Error{status;details;constructor(t,e=400,o){super(t),this.name="AuthError",this.status=e,this.details=o}}let j="financial_auth_session";function D(t){let e={accessToken:t.accessToken,refreshToken:t.refreshToken,expiresAt:Date.now()+1e3*t.expiresIn,user:t.user};return localStorage.setItem(j,JSON.stringify(e)),e}function B(){let t=localStorage.getItem(j);if(!t)return null;try{let e=JSON.parse(t);if(!e||!e.accessToken||!e.refreshToken||!e.user)return localStorage.removeItem(j),null;return e}catch{return localStorage.removeItem(j),null}}function U(){localStorage.removeItem(j)}function F(t){if(t instanceof M){if(401===t.status)return t.message||"E-mail ou senha incorretos.";if(429===t.status)return"Muitas tentativas de acesso. Por favor, aguarde alguns instantes.";if(t.details?.validationErrors){let e=Object.values(t.details.validationErrors);if(e.length>0)return e[0]}if(t.message)return t.message}return t instanceof Error&&t.message?t.message.includes("Failed to fetch")||t.message.includes("NetworkError")?"Não foi possível conectar ao servidor. Verifique sua conexão.":t.message:"Ocorreu um erro inesperado. Tente novamente."}async function K(t,e=fetch,o=z()){let a;try{a=await e(`${o}/auth/login`,{method:"POST",headers:{"Content-Type":"application/json",Accept:"application/json"},body:JSON.stringify(t)})}catch{throw new M("Não foi possível conectar ao servidor. Verifique sua conexão.",0)}if(!a.ok){let t;try{t=await a.json()}catch{}if(401===a.status)throw new M(t?.message||"E-mail ou senha incorretos.",401,t);if(429===a.status)throw new M(t?.message||"Muitas tentativas. Tente novamente mais tarde.",429,t);throw new M(t?.message||`Falha na autentica\xe7\xe3o (HTTP ${a.status})`,a.status,t)}return await a.json()}async function X(t,e=fetch,o=z()){try{await e(`${o}/auth/logout`,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({refreshToken:t})})}catch{}}t.s(["W",0,M,"j",0,U,"E",0,F,"m",0,B,"t",0,K,"b",0,X,"P",0,D],86909);let H=(0,o.createContext)(void 0);t.s(["Z",0,function({children:t}){let[r,n]=(0,o.useState)(null),[s,i]=(0,o.useState)(!0),l=(0,a.useRouter)();(0,o.useEffect)(()=>{try{let t=B();t&&n(t)}finally{i(!1)}},[]);let f=(0,o.useCallback)(async(t,e,o)=>{try{let a=await K({email:t,password:e}),r=D(a);return n(r),E.success(`Bem-vindo, ${r.user.fullName}!`),o?l.push(o):l.push("/"),!0}catch(e){let t=F(e);return E.error(t),!1}},[l]),c=(0,o.useCallback)(async()=>{let t=r||B();if(t?.refreshToken)try{await X(t.refreshToken)}catch{}U(),n(null),E.info("Você saiu do sistema."),l.push("/login")},[r,l]),u={user:r?.user||null,token:r?.accessToken||null,isLoading:s,isAuthenticated:!!r?.accessToken,login:f,logout:c};return(0,e.jsx)(H.Provider,{value:u,children:t})},"F",0,function(){let t=(0,o.useContext)(H);if(!t)throw Error("useAuth must be used within an AuthProvider");return t}],94690)}],18566,(t,e,o)=>{e.exports=t.r(76562)}]);