.class public Lio/github/pablocousep/cinevault/MainActivity;
.super Landroid/app/Activity;
.source "MainActivity.java"


# static fields
.field private static final HOME:Ljava/lang/String; = "file:///android_asset/index.html"

.field private static final PICK_FILE:I = 0x1


# instance fields
.field private fileCallback:Landroid/webkit/ValueCallback;
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "Landroid/webkit/ValueCallback<",
            "[",
            "Landroid/net/Uri;",
            ">;"
        }
    .end annotation
.end field

.field private web:Landroid/webkit/WebView;


# direct methods
.method public static synthetic $r8$lambda$bFBaJUFV1dnI2Pz_mtXWoBV9QPI(Lio/github/pablocousep/cinevault/MainActivity;Ljava/lang/String;)V
    .locals 0

    invoke-direct {p0, p1}, Lio/github/pablocousep/cinevault/MainActivity;->lambda$onBackPressed$0(Ljava/lang/String;)V

    return-void
.end method

.method static bridge synthetic -$$Nest$fgetfileCallback(Lio/github/pablocousep/cinevault/MainActivity;)Landroid/webkit/ValueCallback;
    .locals 0

    iget-object p0, p0, Lio/github/pablocousep/cinevault/MainActivity;->fileCallback:Landroid/webkit/ValueCallback;

    return-object p0
.end method

.method static bridge synthetic -$$Nest$fputfileCallback(Lio/github/pablocousep/cinevault/MainActivity;Landroid/webkit/ValueCallback;)V
    .locals 0

    iput-object p1, p0, Lio/github/pablocousep/cinevault/MainActivity;->fileCallback:Landroid/webkit/ValueCallback;

    return-void
.end method

.method public constructor <init>()V
    .locals 0

    .line 16
    invoke-direct {p0}, Landroid/app/Activity;-><init>()V

    return-void
.end method

.method private synthetic lambda$onBackPressed$0(Ljava/lang/String;)V
    .locals 1

    .line 103
    const-string v0, "true"

    invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result p1

    if-nez p1, :cond_0

    .line 104
    invoke-virtual {p0}, Lio/github/pablocousep/cinevault/MainActivity;->finish()V

    :cond_0
    return-void
.end method


# virtual methods
.method protected onActivityResult(IILandroid/content/Intent;)V
    .locals 1

    .line 84
    invoke-super {p0, p1, p2, p3}, Landroid/app/Activity;->onActivityResult(IILandroid/content/Intent;)V

    const/4 v0, 0x1

    if-ne p1, v0, :cond_0

    .line 85
    iget-object p1, p0, Lio/github/pablocousep/cinevault/MainActivity;->fileCallback:Landroid/webkit/ValueCallback;

    if-eqz p1, :cond_0

    .line 86
    invoke-static {p2, p3}, Landroid/webkit/WebChromeClient$FileChooserParams;->parseResult(ILandroid/content/Intent;)[Landroid/net/Uri;

    move-result-object p2

    invoke-interface {p1, p2}, Landroid/webkit/ValueCallback;->onReceiveValue(Ljava/lang/Object;)V

    const/4 p1, 0x0

    .line 87
    iput-object p1, p0, Lio/github/pablocousep/cinevault/MainActivity;->fileCallback:Landroid/webkit/ValueCallback;

    :cond_0
    return-void
.end method

.method public onBackPressed()V
    .locals 3

    .line 100
    iget-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    new-instance v1, Lio/github/pablocousep/cinevault/MainActivity$$ExternalSyntheticLambda0;

    invoke-direct {v1, p0}, Lio/github/pablocousep/cinevault/MainActivity$$ExternalSyntheticLambda0;-><init>(Lio/github/pablocousep/cinevault/MainActivity;)V

    const-string v2, "(function(){try{return !!(window.__back&&window.__back())}catch(e){return false}})()"

    invoke-virtual {v0, v2, v1}, Landroid/webkit/WebView;->evaluateJavascript(Ljava/lang/String;Landroid/webkit/ValueCallback;)V

    return-void
.end method

.method protected onCreate(Landroid/os/Bundle;)V
    .locals 2

    .line 26
    invoke-super {p0, p1}, Landroid/app/Activity;->onCreate(Landroid/os/Bundle;)V

    # Barra de estado transparente, sin velo, con la app dibujada debajo (pantalla completa por arriba)
    invoke-virtual {p0}, Landroid/app/Activity;->getWindow()Landroid/view/Window;

    move-result-object v0

    const/high16 v1, 0x4000000

    invoke-virtual {v0, v1}, Landroid/view/Window;->clearFlags(I)V

    const/high16 v1, -0x80000000

    invoke-virtual {v0, v1}, Landroid/view/Window;->addFlags(I)V

    const/4 v1, 0x0

    invoke-virtual {v0, v1}, Landroid/view/Window;->setStatusBarColor(I)V

    invoke-virtual {v0}, Landroid/view/Window;->getDecorView()Landroid/view/View;

    move-result-object v0

    const/16 v1, 0x500

    invoke-virtual {v0, v1}, Landroid/view/View;->setSystemUiVisibility(I)V

    .line 28
    new-instance v0, Landroid/webkit/WebView;

    invoke-direct {v0, p0}, Landroid/webkit/WebView;-><init>(Landroid/content/Context;)V

    iput-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    const/high16 v1, -0x1000000

    .line 29
    invoke-virtual {v0, v1}, Landroid/webkit/WebView;->setBackgroundColor(I)V

    .line 30
    iget-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    const/4 v1, 0x2

    invoke-virtual {v0, v1}, Landroid/webkit/WebView;->setOverScrollMode(I)V

    .line 31
    iget-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    invoke-virtual {p0, v0}, Lio/github/pablocousep/cinevault/MainActivity;->setContentView(Landroid/view/View;)V

    .line 33
    iget-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    invoke-virtual {v0}, Landroid/webkit/WebView;->getSettings()Landroid/webkit/WebSettings;

    move-result-object v0

    const/4 v1, 0x1

    .line 34
    invoke-virtual {v0, v1}, Landroid/webkit/WebSettings;->setJavaScriptEnabled(Z)V

    .line 35
    invoke-virtual {v0, v1}, Landroid/webkit/WebSettings;->setDomStorageEnabled(Z)V

    .line 36
    invoke-virtual {v0, v1}, Landroid/webkit/WebSettings;->setDatabaseEnabled(Z)V

    .line 38
    iget-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    new-instance v1, Lio/github/pablocousep/cinevault/MainActivity$1;

    invoke-direct {v1, p0}, Lio/github/pablocousep/cinevault/MainActivity$1;-><init>(Lio/github/pablocousep/cinevault/MainActivity;)V

    invoke-virtual {v0, v1}, Landroid/webkit/WebView;->setWebViewClient(Landroid/webkit/WebViewClient;)V

    .line 54
    iget-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    new-instance v1, Lio/github/pablocousep/cinevault/MainActivity$2;

    invoke-direct {v1, p0}, Lio/github/pablocousep/cinevault/MainActivity$2;-><init>(Lio/github/pablocousep/cinevault/MainActivity;)V

    invoke-virtual {v0, v1}, Landroid/webkit/WebView;->setWebChromeClient(Landroid/webkit/WebChromeClient;)V

    if-nez p1, :cond_0

    .line 76
    iget-object p1, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    const-string v0, "file:///android_asset/index.html"

    invoke-virtual {p1, v0}, Landroid/webkit/WebView;->loadUrl(Ljava/lang/String;)V

    goto :goto_0

    .line 78
    :cond_0
    iget-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    invoke-virtual {v0, p1}, Landroid/webkit/WebView;->restoreState(Landroid/os/Bundle;)Landroid/webkit/WebBackForwardList;

    :goto_0
    return-void
.end method

.method protected onSaveInstanceState(Landroid/os/Bundle;)V
    .locals 1

    .line 93
    invoke-super {p0, p1}, Landroid/app/Activity;->onSaveInstanceState(Landroid/os/Bundle;)V

    .line 94
    iget-object v0, p0, Lio/github/pablocousep/cinevault/MainActivity;->web:Landroid/webkit/WebView;

    invoke-virtual {v0, p1}, Landroid/webkit/WebView;->saveState(Landroid/os/Bundle;)Landroid/webkit/WebBackForwardList;

    return-void
.end method
