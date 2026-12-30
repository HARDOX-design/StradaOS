# Conversión de color: HDR (el celular de siempre) o normal (HDR apagado)
import subprocess
HDR="scale=1080:1920:flags=lanczos,zscale=t=linear:npl=203,format=gbrpf32le,tonemap=mobius:desat=0,zscale=p=bt2020:t=bt709:m=bt709:r=tv,format=yuv420p,setparams=color_primaries=bt709,format=gbrp,colorchannelmixer=rr=.95:bb=1.05,eq=saturation=1.04,format=yuv420p"
SDR="scale=1080:1920:force_original_aspect_ratio=increase:flags=lanczos,crop=1080:1920,format=yuv420p"
def tono(f):
    t=subprocess.run(['ffprobe','-v','error','-select_streams','v:0','-show_entries','stream=color_transfer','-of','csv=p=0',f],capture_output=True,text=True).stdout.strip(' ,\n')
    return HDR if t in('smpte2084','arib-std-b67') else SDR
